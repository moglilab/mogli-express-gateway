package com.moglix.gateway.auth.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.moglix.gateway.auth.dto.GatewayLoginResponse;
import com.moglix.gateway.auth.dto.GatewayLogoutRequest;
import com.moglix.gateway.auth.dto.GatewayLogoutResponse;
import com.moglix.gateway.auth.dto.GatewayMicrosoftLoginRequest;
import com.moglix.gateway.auth.dto.GatewayRefreshRequest;
import com.moglix.gateway.auth.service.GatewayAuthService;
import com.moglix.gateway.common.ApiResponse;
import com.moglix.gateway.common.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/gateway/api/v1/auth")
public class GatewayAuthController {

    private static final Logger log = LoggerFactory.getLogger(GatewayAuthController.class);

    private final GatewayAuthService gatewayAuthService;

    public GatewayAuthController(GatewayAuthService gatewayAuthService) {
        this.gatewayAuthService = gatewayAuthService;
    }

    @PostMapping({"/microsoft", "/login", "/entra/login"})
    public ApiResponse<GatewayLoginResponse> loginWithMicrosoft(
            @Valid @RequestBody GatewayMicrosoftLoginRequest body,
            HttpServletRequest request
    ) {
        String requestId = request.getHeader(RequestIdFilter.REQUEST_ID_HEADER);
        log.info("Gateway Microsoft login request received: path={}, requestId={}", request.getRequestURI(), requestId);
        GatewayLoginResponse response = gatewayAuthService.loginWithMicrosoft(
                body.token(),
                requestId,
                request.getHeader(HttpHeaders.USER_AGENT)
        );
        return ApiResponse.ok("FTL-200", "Authentication successful", response, requestId);
    }

    @PostMapping("/refresh")
    public ApiResponse<JsonNode> refresh(
            @Valid @RequestBody GatewayRefreshRequest body,
            HttpServletRequest request
    ) {
        String requestId = request.getHeader(RequestIdFilter.REQUEST_ID_HEADER);
        log.info("Gateway token refresh request received: project={}, requestId={}", body.project(), requestId);
        JsonNode response = gatewayAuthService.refresh(
                body.project(),
                body.refreshToken(),
                requestId,
                request.getHeader(HttpHeaders.USER_AGENT)
        );
        return ApiResponse.ok("FTL-200", "Token refreshed successfully", response, requestId);
    }

    @PostMapping("/logout")
    public ApiResponse<GatewayLogoutResponse> logout(
            @RequestBody(required = false) GatewayLogoutRequest body,
            HttpServletRequest request
    ) {
        String requestId = request.getHeader(RequestIdFilter.REQUEST_ID_HEADER);
        log.info("Gateway logout request received: requestId={}", requestId);
        GatewayLogoutRequest resolvedBody = body;
        if (resolvedBody == null) {
            String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
            resolvedBody = new GatewayLogoutRequest(authHeader, authHeader, null);
        }
        GatewayLogoutResponse response = gatewayAuthService.logout(resolvedBody, requestId);
        return ApiResponse.ok("FTL-200", "Logout processed", response, requestId);
    }
}
