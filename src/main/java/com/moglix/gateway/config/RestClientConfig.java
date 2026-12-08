package com.moglix.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

    @Bean
    public RestClient.Builder gatewayRestClientBuilder(GatewayProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.getServices().getConnectTimeoutMs());
        factory.setReadTimeout(properties.getServices().getReadTimeoutMs());
        return RestClient.builder().requestFactory(factory);
    }
}
