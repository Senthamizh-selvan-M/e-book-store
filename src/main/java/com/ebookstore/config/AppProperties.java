package com.ebookstore.config;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Typed view of the {@code app.*} settings in application.properties. */
@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, Cors cors, Rewards rewards, Pricing pricing, Orders orders, Seed seed) {

    public record Jwt(String secret, long expirationMinutes, String issuer) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record Rewards(BigDecimal pointValue, int welcomeBonus) {
    }

    public record Pricing(BigDecimal discountThreshold, BigDecimal discountRate,
                          BigDecimal freeShippingThreshold, BigDecimal shippingFee) {
    }

    public record Orders(long cancellationWindowHours, int maxQuantityPerItem) {
    }

    public record Seed(boolean enabled, String adminPassword, String customerPassword) {
    }
}
