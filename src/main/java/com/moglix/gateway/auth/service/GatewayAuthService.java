package com.moglix.gateway.auth.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.moglix.gateway.auth.dto.GatewayLoginResponse;
import com.moglix.gateway.auth.dto.GatewayLogoutRequest;
import com.moglix.gateway.auth.dto.GatewayLogoutResponse;
import com.moglix.gateway.auth.dto.ProjectCode;
import com.moglix.gateway.auth.service.DownstreamAuthClient.DownstreamCallResult;
import com.moglix.gateway.common.GatewayException;
import com.moglix.gateway.common.RequestIdFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

@Service
public class GatewayAuthService {

    private static final Logger log = LoggerFactory.getLogger(GatewayAuthService.class);

    private final DownstreamAuthClient downstreamAuthClient;

    public GatewayAuthService(DownstreamAuthClient downstreamAuthClient) {
        this.downstreamAuthClient = downstreamAuthClient;
    }

    public GatewayLoginResponse loginWithMicrosoft(String microsoftToken, String requestId, String userAgent) {
        long startNanos = System.nanoTime();
        String mdcRequestId = resolveMdcRequestId(requestId);

        CompletableFuture<DownstreamCallResult> intracityFuture = supplyWithMdc(mdcRequestId,
                () -> downstreamAuthClient.loginWithMicrosoft(ProjectCode.INTRACITY, microsoftToken, requestId, userAgent));
        CompletableFuture<DownstreamCallResult> intercityFuture = supplyWithMdc(mdcRequestId,
                () -> downstreamAuthClient.loginWithMicrosoft(ProjectCode.INTERCITY, microsoftToken, requestId, userAgent));

        DownstreamCallResult intracityResult = intracityFuture.join();
        DownstreamCallResult intercityResult = intercityFuture.join();

        Map<ProjectCode, JsonNode> sessions = new EnumMap<>(ProjectCode.class);
        List<ProjectCode> availableProjects = new ArrayList<>();
        List<GatewayLoginResponse.ServiceWarning> warnings = new ArrayList<>();

        collectLoginOutcome(ProjectCode.INTRACITY, intracityResult, sessions, availableProjects, warnings);
        collectLoginOutcome(ProjectCode.INTERCITY, intercityResult, sessions, availableProjects, warnings);

        long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
        if (sessions.isEmpty()) {
            GatewayException failure = resolveAggregateFailure(intracityResult, intercityResult);
            log.warn("Gateway Microsoft login failed across all portals: status={}, code={}, durationMs={}",
                    failure.getStatus().value(), failure.getErrorCode(), durationMs);
            throw failure;
        }

        GatewayLoginResponse.UserSummary userSummary = extractUserSummary(sessions);
        log.info("Gateway Microsoft login succeeded: email={}, availableProjects={}, warningCount={}, durationMs={}",
                userSummary != null ? userSummary.email() : null, availableProjects, warnings.size(), durationMs);
        return new GatewayLoginResponse(userSummary, availableProjects, sessions, warnings);
    }

    public JsonNode refresh(ProjectCode project, String refreshToken, String requestId, String userAgent) {
        long startNanos = System.nanoTime();
        DownstreamCallResult result = downstreamAuthClient.refresh(project, refreshToken, requestId, userAgent);
        long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
        if (result.success()) {
            log.info("Gateway token refresh succeeded: project={}, durationMs={}", project, durationMs);
            return result.data();
        }
        HttpStatus status = HttpStatus.resolve(result.statusCode());
        if (status == null) {
            status = HttpStatus.BAD_GATEWAY;
        }
        log.warn("Gateway token refresh failed: project={}, status={}, code={}, durationMs={}",
                project, status.value(), result.errorCode(), durationMs);
        throw new GatewayException(status, result.errorCode(), result.errorMessage());
    }

    public GatewayLogoutResponse logout(GatewayLogoutRequest request, String requestId) {
        String intracityToken = request != null ? request.resolveToken(ProjectCode.INTRACITY) : null;
        String intercityToken = request != null ? request.resolveToken(ProjectCode.INTERCITY) : null;

        if ((intracityToken == null || intracityToken.isBlank())
                && (intercityToken == null || intercityToken.isBlank())) {
            log.warn("Gateway logout rejected: no project access token provided");
            throw new GatewayException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "At least one project access token is required for logout");
        }

        String mdcRequestId = resolveMdcRequestId(requestId);
        CompletableFuture<DownstreamCallResult> intracityFuture = (intracityToken != null && !intracityToken.isBlank())
                ? supplyWithMdc(mdcRequestId, () -> downstreamAuthClient.logout(ProjectCode.INTRACITY, intracityToken, requestId))
                : null;
        CompletableFuture<DownstreamCallResult> intercityFuture = (intercityToken != null && !intercityToken.isBlank())
                ? supplyWithMdc(mdcRequestId, () -> downstreamAuthClient.logout(ProjectCode.INTERCITY, intercityToken, requestId))
                : null;

        List<ProjectCode> loggedOut = new ArrayList<>();
        List<GatewayLoginResponse.ServiceWarning> warnings = new ArrayList<>();

        if (intracityFuture != null) {
            DownstreamCallResult res = intracityFuture.join();
            if (res.success()) {
                loggedOut.add(ProjectCode.INTRACITY);
            } else {
                warnings.add(new GatewayLoginResponse.ServiceWarning(ProjectCode.INTRACITY, res.errorCode(), res.errorMessage()));
            }
        }
        if (intercityFuture != null) {
            DownstreamCallResult res = intercityFuture.join();
            if (res.success()) {
                loggedOut.add(ProjectCode.INTERCITY);
            } else {
                warnings.add(new GatewayLoginResponse.ServiceWarning(ProjectCode.INTERCITY, res.errorCode(), res.errorMessage()));
            }
        }

        log.info("Gateway logout completed: loggedOutProjects={}, warningCount={}", loggedOut, warnings.size());
        return new GatewayLogoutResponse(loggedOut, warnings);
    }

    private CompletableFuture<DownstreamCallResult> supplyWithMdc(
            String requestId,
            Supplier<DownstreamCallResult> supplier
    ) {
        return CompletableFuture.supplyAsync(() -> {
            if (requestId != null && !requestId.isBlank()) {
                MDC.put(RequestIdFilter.REQUEST_ID_MDC_KEY, requestId);
            }
            try {
                return supplier.get();
            } finally {
                MDC.remove(RequestIdFilter.REQUEST_ID_MDC_KEY);
            }
        });
    }

    private String resolveMdcRequestId(String requestId) {
        if (requestId != null && !requestId.isBlank()) {
            return requestId;
        }
        return MDC.get(RequestIdFilter.REQUEST_ID_MDC_KEY);
    }

    private void collectLoginOutcome(
            ProjectCode project,
            DownstreamCallResult result,
            Map<ProjectCode, JsonNode> sessions,
            List<ProjectCode> availableProjects,
            List<GatewayLoginResponse.ServiceWarning> warnings
    ) {
        if (result.success() && result.data() != null) {
            sessions.put(project, result.data());
            availableProjects.add(project);
            return;
        }
        if (!result.isClientRejection()) {
            warnings.add(new GatewayLoginResponse.ServiceWarning(project, result.errorCode(), result.errorMessage()));
        } else {
            log.info("Downstream portal denied login: project={}, status={}, code={}",
                    project, result.statusCode(), result.errorCode());
        }
    }

    private GatewayException resolveAggregateFailure(DownstreamCallResult intracity, DownstreamCallResult intercity) {
        if (intracity.statusCode() == 403 || intercity.statusCode() == 403) {
            String message = intracity.statusCode() == 403 ? intracity.errorMessage() : intercity.errorMessage();
            String code = intracity.statusCode() == 403 ? intracity.errorCode() : intercity.errorCode();
            return new GatewayException(
                    HttpStatus.FORBIDDEN,
                    code != null ? code : "USER_INACTIVE_OR_UNREGISTERED",
                    message != null ? message : "User is not active or registered in any FTL portal"
            );
        }
        if (intracity.statusCode() == 401 || intercity.statusCode() == 401) {
            return new GatewayException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Invalid or expired Microsoft token");
        }
        if (intracity.statusCode() >= 400 && intracity.statusCode() < 500) {
            return new GatewayException(HttpStatus.valueOf(intracity.statusCode()), intracity.errorCode(), intracity.errorMessage());
        }
        if (intercity.statusCode() >= 400 && intercity.statusCode() < 500) {
            return new GatewayException(HttpStatus.valueOf(intercity.statusCode()), intercity.errorCode(), intercity.errorMessage());
        }
        return new GatewayException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", "Authentication services are currently unavailable");
    }

    private GatewayLoginResponse.UserSummary extractUserSummary(Map<ProjectCode, JsonNode> sessions) {
        JsonNode preferred = sessions.containsKey(ProjectCode.INTRACITY)
                ? sessions.get(ProjectCode.INTRACITY)
                : sessions.get(ProjectCode.INTERCITY);
        if (preferred == null || !preferred.has("user")) {
            return null;
        }
        JsonNode user = preferred.get("user");
        String email = user.hasNonNull("email") ? user.get("email").asText() : null;
        String displayName = null;
        if (user.hasNonNull("displayName")) {
            displayName = user.get("displayName").asText();
        } else if (user.hasNonNull("name")) {
            displayName = user.get("name").asText();
        }
        return new GatewayLoginResponse.UserSummary(email, displayName);
    }
}
