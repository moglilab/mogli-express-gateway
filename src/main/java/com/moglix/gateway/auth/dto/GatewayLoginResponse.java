package com.moglix.gateway.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record GatewayLoginResponse(
        UserSummary user,
        List<ProjectCode> availableProjects,
        Map<ProjectCode, JsonNode> sessions,
        List<ServiceWarning> warnings
) {
    public record UserSummary(
            String email,
            String displayName
    ) {
    }

    public record ServiceWarning(
            ProjectCode project,
            String code,
            String message
    ) {
    }
}
