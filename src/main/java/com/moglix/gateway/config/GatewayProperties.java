package com.moglix.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "gateway")
public class GatewayProperties {

    private final Services services = new Services();
    private final Cors cors = new Cors();

    public Services getServices() {
        return services;
    }

    public Cors getCors() {
        return cors;
    }

    public static class Services {
        private final Endpoint intracity = new Endpoint("http://localhost:8081");
        private final Endpoint intercity = new Endpoint("http://localhost:8082");
        private int connectTimeoutMs = 5000;
        private int readTimeoutMs = 15000;

        public Endpoint getIntracity() {
            return intracity;
        }

        public Endpoint getIntercity() {
            return intercity;
        }

        public int getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        public void setConnectTimeoutMs(int connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        public int getReadTimeoutMs() {
            return readTimeoutMs;
        }

        public void setReadTimeoutMs(int readTimeoutMs) {
            this.readTimeoutMs = readTimeoutMs;
        }

        public static class Endpoint {
            private String baseUrl;

            public Endpoint() {
            }

            public Endpoint(String baseUrl) {
                this.baseUrl = baseUrl;
            }

            public String getBaseUrl() {
                return baseUrl;
            }

            public void setBaseUrl(String baseUrl) {
                this.baseUrl = baseUrl;
            }
        }
    }

    public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>();

        public List<String> getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(List<String> allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }
    }
}
