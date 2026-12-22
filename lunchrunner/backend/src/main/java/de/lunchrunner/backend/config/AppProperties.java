package de.lunchrunner.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "lunchrunner")
public record AppProperties(
        String timezone,
        String ipSalt,
        String uploadDir,
        String adminRole,
        Keycloak keycloak,
        String sitePassword) {

    public record Keycloak(String issuer, String jwksUri) {}
}
