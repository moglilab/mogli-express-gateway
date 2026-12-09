package com.moglix.gateway;

import com.moglix.gateway.auth.dto.GatewayLoginResponse;
import com.moglix.gateway.auth.dto.ProjectCode;
import com.moglix.gateway.auth.service.GatewayAuthService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class GatewayRoutingAndAuthControllerTest {

    private static HttpServer intracityMockServer;
    private static HttpServer intercityMockServer;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private GatewayAuthService gatewayAuthService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @DynamicPropertySource
    static void registerDownstreamServers(DynamicPropertyRegistry registry) throws Exception {
        intracityMockServer = HttpServer.create(new InetSocketAddress(0), 0);
        intracityMockServer.createContext("/api/v1/vendors", exchange -> {
            String auth = exchange.getRequestHeaders().getFirst("Authorization");
            String body = "{\"source\":\"intracity\",\"auth\":\"" + auth + "\"}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        intracityMockServer.start();

        intercityMockServer = HttpServer.create(new InetSocketAddress(0), 0);
        intercityMockServer.createContext("/api/v1/rfqs", exchange -> {
            String auth = exchange.getRequestHeaders().getFirst("Authorization");
            String body = "{\"source\":\"intercity\",\"auth\":\"" + auth + "\"}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        intercityMockServer.start();

        registry.add("gateway.services.intracity.base-url", () -> "http://localhost:" + intracityMockServer.getAddress().getPort());
        registry.add("gateway.services.intercity.base-url", () -> "http://localhost:" + intercityMockServer.getAddress().getPort());
        registry.add("GATEWAY_INTRACITY_BASE_URL", () -> "http://localhost:" + intracityMockServer.getAddress().getPort());
        registry.add("GATEWAY_INTERCITY_BASE_URL", () -> "http://localhost:" + intercityMockServer.getAddress().getPort());
    }

    @AfterAll
    static void stopServers() {
        if (intracityMockServer != null) intracityMockServer.stop(0);
        if (intercityMockServer != null) intercityMockServer.stop(0);
    }

    @Test
    void shouldProxyIntracityAndIntercityRoutesWithPrefixStrippedAndAuthPreserved() throws Exception {
        mockMvc.perform(get("/intracity/api/v1/vendors")
                        .header("Authorization", "Bearer intra-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("intracity"))
                .andExpect(jsonPath("$.auth").value("Bearer intra-token"));

        mockMvc.perform(get("/intercity/api/v1/rfqs")
                        .header("Authorization", "Bearer inter-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("intercity"))
                .andExpect(jsonPath("$.auth").value("Bearer inter-token"));
    }

    @Test
    void shouldExposeGatewayLoginEndpoint() throws Exception {
        GatewayLoginResponse loginResponse = new GatewayLoginResponse(
                new GatewayLoginResponse.UserSummary("admin@moglix.com", "Admin"),
                List.of(ProjectCode.INTRACITY, ProjectCode.INTERCITY),
                Map.of(
                        ProjectCode.INTRACITY, objectMapper.readTree("{\"accessToken\":\"intra-jwt\"}"),
                        ProjectCode.INTERCITY, objectMapper.readTree("{\"accessToken\":\"inter-jwt\"}")
                ),
                List.of()
        );
        when(gatewayAuthService.loginWithMicrosoft(eq("ms-id-token"), any(), any())).thenReturn(loginResponse);

        mockMvc.perform(post("/gateway/api/v1/auth/microsoft")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"ms-id-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.availableProjects[0]").value("INTRACITY"))
                .andExpect(jsonPath("$.data.sessions.INTRACITY.accessToken").value("intra-jwt"))
                .andExpect(jsonPath("$.data.sessions.INTERCITY.accessToken").value("inter-jwt"));
    }

    @Test
    void shouldRespond200OnPingAliasesAnd404OnUnknownRoutes() throws Exception {
        mockMvc.perform(get("/gateway/api/v1/system/ping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("pong"));

        mockMvc.perform(get("/system/ping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("pong"));

        mockMvc.perform(get("/favicon.ico"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
