package com.moglix.gateway.auth.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moglix.gateway.auth.dto.GatewayLoginResponse;
import com.moglix.gateway.auth.dto.GatewayLogoutRequest;
import com.moglix.gateway.auth.dto.GatewayLogoutResponse;
import com.moglix.gateway.auth.dto.ProjectCode;
import com.moglix.gateway.auth.service.DownstreamAuthClient.DownstreamCallResult;
import com.moglix.gateway.common.GatewayException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GatewayAuthServiceTest {

    @Mock
    private DownstreamAuthClient downstreamAuthClient;

    private GatewayAuthService gatewayAuthService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        gatewayAuthService = new GatewayAuthService(downstreamAuthClient);
    }

    @Test
    void shouldReturnBothTokensWhenUserActiveInBothServices() throws Exception {
        JsonNode intraData = objectMapper.readTree("{\"accessToken\":\"intra-jwt\",\"refreshToken\":\"intra-ref\",\"user\":{\"email\":\"admin@moglix.com\",\"displayName\":\"Admin User\"}}");
        JsonNode interData = objectMapper.readTree("{\"accessToken\":\"inter-jwt\",\"refreshToken\":\"inter-ref\",\"user\":{\"email\":\"admin@moglix.com\",\"name\":\"Admin User\"}}");

        when(downstreamAuthClient.loginWithMicrosoft(ProjectCode.INTRACITY, "ms-token", "req-1", "JUnit"))
                .thenReturn(DownstreamCallResult.success(200, intraData));
        when(downstreamAuthClient.loginWithMicrosoft(ProjectCode.INTERCITY, "ms-token", "req-1", "JUnit"))
                .thenReturn(DownstreamCallResult.success(200, interData));

        GatewayLoginResponse response = gatewayAuthService.loginWithMicrosoft("ms-token", "req-1", "JUnit");

        Assertions.assertEquals(List.of(ProjectCode.INTRACITY, ProjectCode.INTERCITY), response.availableProjects());
        Assertions.assertEquals("intra-jwt", response.sessions().get(ProjectCode.INTRACITY).get("accessToken").asText());
        Assertions.assertEquals("inter-jwt", response.sessions().get(ProjectCode.INTERCITY).get("accessToken").asText());
        Assertions.assertEquals("admin@moglix.com", response.user().email());
        Assertions.assertEquals("Admin User", response.user().displayName());
        Assertions.assertTrue(response.warnings().isEmpty());
    }

    @Test
    void shouldReturnOnlySingleTokenWhenOtherServiceReturns403() throws Exception {
        JsonNode interData = objectMapper.readTree("{\"accessToken\":\"inter-jwt\",\"user\":{\"email\":\"demand@moglix.com\",\"name\":\"Demand KAM\"}}");

        when(downstreamAuthClient.loginWithMicrosoft(ProjectCode.INTRACITY, "ms-token", "req-2", "JUnit"))
                .thenReturn(DownstreamCallResult.failure(403, "USER_INACTIVE_OR_UNREGISTERED", "Not registered"));
        when(downstreamAuthClient.loginWithMicrosoft(ProjectCode.INTERCITY, "ms-token", "req-2", "JUnit"))
                .thenReturn(DownstreamCallResult.success(200, interData));

        GatewayLoginResponse response = gatewayAuthService.loginWithMicrosoft("ms-token", "req-2", "JUnit");

        Assertions.assertEquals(List.of(ProjectCode.INTERCITY), response.availableProjects());
        Assertions.assertFalse(response.sessions().containsKey(ProjectCode.INTRACITY));
        Assertions.assertEquals("inter-jwt", response.sessions().get(ProjectCode.INTERCITY).get("accessToken").asText());
        Assertions.assertTrue(response.warnings().isEmpty());
    }

    @Test
    void shouldReturn403WhenBothServicesRejectUser() {
        when(downstreamAuthClient.loginWithMicrosoft(ProjectCode.INTRACITY, "ms-token", "req-3", "JUnit"))
                .thenReturn(DownstreamCallResult.failure(403, "USER_INACTIVE_OR_UNREGISTERED", "Not active"));
        when(downstreamAuthClient.loginWithMicrosoft(ProjectCode.INTERCITY, "ms-token", "req-3", "JUnit"))
                .thenReturn(DownstreamCallResult.failure(403, "USER_INACTIVE_OR_UNREGISTERED", "Not registered"));

        GatewayException ex = Assertions.assertThrows(
                GatewayException.class,
                () -> gatewayAuthService.loginWithMicrosoft("ms-token", "req-3", "JUnit")
        );

        Assertions.assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        Assertions.assertEquals("USER_INACTIVE_OR_UNREGISTERED", ex.getErrorCode());
    }

    @Test
    void shouldStillReturnHealthySessionWithWarningWhenOtherServiceUnavailable() throws Exception {
        JsonNode intraData = objectMapper.readTree("{\"accessToken\":\"intra-jwt\",\"user\":{\"email\":\"ops@moglix.com\",\"displayName\":\"Ops\"}}");

        when(downstreamAuthClient.loginWithMicrosoft(ProjectCode.INTRACITY, "ms-token", "req-4", "JUnit"))
                .thenReturn(DownstreamCallResult.success(200, intraData));
        when(downstreamAuthClient.loginWithMicrosoft(ProjectCode.INTERCITY, "ms-token", "req-4", "JUnit"))
                .thenReturn(DownstreamCallResult.unreachable("SERVICE_UNAVAILABLE", "INTERCITY auth service unavailable"));

        GatewayLoginResponse response = gatewayAuthService.loginWithMicrosoft("ms-token", "req-4", "JUnit");

        Assertions.assertEquals(List.of(ProjectCode.INTRACITY), response.availableProjects());
        Assertions.assertEquals(1, response.warnings().size());
        Assertions.assertEquals(ProjectCode.INTERCITY, response.warnings().get(0).project());
    }

    @Test
    void shouldFanOutLogoutToProvidedSessions() {
        when(downstreamAuthClient.logout(ProjectCode.INTRACITY, "intra-jwt", "req-5"))
                .thenReturn(DownstreamCallResult.success(200, null));
        when(downstreamAuthClient.logout(ProjectCode.INTERCITY, "inter-jwt", "req-5"))
                .thenReturn(DownstreamCallResult.success(200, null));

        GatewayLogoutRequest req = new GatewayLogoutRequest(
                null,
                null,
                Map.of(ProjectCode.INTRACITY, "intra-jwt", ProjectCode.INTERCITY, "inter-jwt")
        );

        GatewayLogoutResponse response = gatewayAuthService.logout(req, "req-5");

        Assertions.assertEquals(2, response.loggedOutProjects().size());
        Assertions.assertTrue(response.warnings().isEmpty());
        verify(downstreamAuthClient).logout(ProjectCode.INTRACITY, "intra-jwt", "req-5");
        verify(downstreamAuthClient).logout(ProjectCode.INTERCITY, "inter-jwt", "req-5");
    }
}
