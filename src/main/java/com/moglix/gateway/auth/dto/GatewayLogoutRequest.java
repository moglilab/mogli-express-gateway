package com.moglix.gateway.auth.dto;

import java.util.Map;

public record GatewayLogoutRequest(
        String intracityAccessToken,
        String intercityAccessToken,
        Map<ProjectCode, String> sessions
) {
    public String resolveToken(ProjectCode project) {
        if (sessions != null && sessions.get(project) != null && !sessions.get(project).isBlank()) {
            return sessions.get(project);
        }
        return switch (project) {
            case INTRACITY -> intracityAccessToken;
            case INTERCITY -> intercityAccessToken;
        };
    }
}
