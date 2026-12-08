package com.moglix.gateway.auth.dto;

import java.util.List;

public record GatewayLogoutResponse(
        List<ProjectCode> loggedOutProjects,
        List<GatewayLoginResponse.ServiceWarning> warnings
) {
}
