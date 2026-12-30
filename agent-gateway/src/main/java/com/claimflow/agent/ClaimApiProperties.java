package com.claimflow.agent;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("claim-api")
public record ClaimApiProperties(String baseUrl, Duration connectTimeout, Duration readTimeout) {
}
