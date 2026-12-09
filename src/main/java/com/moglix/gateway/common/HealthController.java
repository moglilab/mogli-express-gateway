package com.moglix.gateway.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    @GetMapping({
            "/gateway/api/v1/system/ping",
            "/api/v1/system/ping",
            "/system/ping",
            "/ping"
    })
    public ApiResponse<String> ping(HttpServletRequest request) {
        String requestId = request.getHeader(RequestIdFilter.REQUEST_ID_HEADER);
        if (requestId == null || requestId.isBlank()) {
            requestId = org.slf4j.MDC.get(RequestIdFilter.REQUEST_ID_MDC_KEY);
        }
        return ApiResponse.ok("FTL-200", "Gateway is healthy", "pong", requestId);
    }
}
