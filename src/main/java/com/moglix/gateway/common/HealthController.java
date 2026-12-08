package com.moglix.gateway.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/gateway/api/v1/system")
public class HealthController {

    @GetMapping("/ping")
    public ApiResponse<String> ping(HttpServletRequest request) {
        return ApiResponse.ok("FTL-200", "Gateway is healthy", "pong", request.getHeader(RequestIdFilter.REQUEST_ID_HEADER));
    }
}
