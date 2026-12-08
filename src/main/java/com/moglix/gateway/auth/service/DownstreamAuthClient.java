package com.moglix.gateway.auth.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moglix.gateway.auth.dto.ProjectCode;
import com.moglix.gateway.common.RequestIdFilter;
import com.moglix.gateway.config.GatewayProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;

@Component
public class DownstreamAuthClient {

    private static final Logger log = LoggerFactory.getLogger(DownstreamAuthClient.class);

    private final RestClient intracityClient;
    private final RestClient intercityClient;
    private final ObjectMapper objectMapper;

    public DownstreamAuthClient(
            RestClient.Builder restClientBuilder,
            GatewayProperties properties,
            ObjectMapper objectMapper
    ) {
        String intracityBaseUrl = stripTrailingSlash(properties.getServices().getIntracity().getBaseUrl());
        String intercityBaseUrl = stripTrailingSlash(properties.getServices().getIntercity().getBaseUrl());
        this.intracityClient = restClientBuilder.baseUrl(intracityBaseUrl).build();
        this.intercityClient = restClientBuilder.baseUrl(intercityBaseUrl).build();
        this.objectMapper = objectMapper;
        log.info("Initialized DownstreamAuthClient: intracityBaseUrl={}, intercityBaseUrl={}, connectTimeoutMs={}, readTimeoutMs={}",
                intracityBaseUrl, intercityBaseUrl,
                properties.getServices().getConnectTimeoutMs(),
                properties.getServices().getReadTimeoutMs());
    }

    public DownstreamCallResult loginWithMicrosoft(
            ProjectCode project,
            String microsoftToken,
            String requestId,
            String userAgent
    ) {
        return postJson(
                project,
                "/api/v1/auth/microsoft",
                Map.of("token", microsoftToken),
                null,
                requestId,
                userAgent
        );
    }

    public DownstreamCallResult refresh(
            ProjectCode project,
            String refreshToken,
            String requestId,
            String userAgent
    ) {
        return postJson(
                project,
                "/api/v1/auth/refresh",
                Map.of("refreshToken", refreshToken),
                null,
                requestId,
                userAgent
        );
    }

    public DownstreamCallResult logout(
            ProjectCode project,
            String accessToken,
            String requestId
    ) {
        String bearer = normalizeBearer(accessToken);
        return postJson(
                project,
                "/api/v1/auth/logout",
                null,
                bearer,
                requestId,
                null
        );
    }

    private DownstreamCallResult postJson(
            ProjectCode project,
            String path,
            Object body,
            String bearerToken,
            String requestId,
            String userAgent
    ) {
        RestClient client = project == ProjectCode.INTRACITY ? intracityClient : intercityClient;
        long startNanos = System.nanoTime();
        log.debug("Calling downstream auth: project={}, path={}", project, path);
        try {
            RestClient.RequestBodySpec spec = client.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON);

            if (requestId != null && !requestId.isBlank()) {
                spec.header(RequestIdFilter.REQUEST_ID_HEADER, requestId);
            }
            if (userAgent != null && !userAgent.isBlank()) {
                spec.header(HttpHeaders.USER_AGENT, userAgent);
            }
            if (bearerToken != null && !bearerToken.isBlank()) {
                spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken);
            }
            if (body != null) {
                spec.body(body);
            }

            String rawBody = spec.retrieve().body(String.class);
            JsonNode root = parseJson(rawBody);
            JsonNode data = root != null && root.has("data") ? root.get("data") : root;
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            log.debug("Downstream auth call succeeded: project={}, path={}, status=200, durationMs={}",
                    project, path, durationMs);
            return DownstreamCallResult.success(200, data);
        } catch (RestClientResponseException ex) {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            int status = ex.getStatusCode().value();
            JsonNode errorBody = parseJson(ex.getResponseBodyAsString());
            String code = textOrDefault(errorBody, "code", "DOWNSTREAM_ERROR_" + status);
            String message = textOrDefault(errorBody, "message", ex.getStatusText());
            log.warn("Downstream auth call failed: project={}, path={}, status={}, code={}, message={}, durationMs={}",
                    project, path, status, code, message, durationMs);
            return DownstreamCallResult.failure(status, code, message);
        } catch (Exception ex) {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            log.error("Downstream auth service unreachable: project={}, path={}, durationMs={}",
                    project, path, durationMs, ex);
            return DownstreamCallResult.unreachable("SERVICE_UNAVAILABLE", project + " auth service unavailable");
        }
    }

    private String stripTrailingSlash(String url) {
        if (url == null) {
            return "";
        }
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private JsonNode parseJson(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(raw);
        } catch (Exception ex) {
            return null;
        }
    }

    private String textOrDefault(JsonNode node, String field, String fallback) {
        if (node != null && node.hasNonNull(field)) {
            String value = node.get(field).asText();
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return fallback;
    }

    private String normalizeBearer(String token) {
        if (token == null) {
            return null;
        }
        String trimmed = token.trim();
        return trimmed.startsWith("Bearer ") ? trimmed.substring(7).trim() : trimmed;
    }

    public record DownstreamCallResult(
            boolean success,
            int statusCode,
            JsonNode data,
            String errorCode,
            String errorMessage
    ) {
        public static DownstreamCallResult success(int statusCode, JsonNode data) {
            return new DownstreamCallResult(true, statusCode, data, null, null);
        }

        public static DownstreamCallResult failure(int statusCode, String errorCode, String errorMessage) {
            return new DownstreamCallResult(false, statusCode, null, errorCode, errorMessage);
        }

        public static DownstreamCallResult unreachable(String errorCode, String errorMessage) {
            return new DownstreamCallResult(false, 503, null, errorCode, errorMessage);
        }

        public boolean isClientRejection() {
            return !success && (statusCode == 401 || statusCode == 403);
        }
    }
}
