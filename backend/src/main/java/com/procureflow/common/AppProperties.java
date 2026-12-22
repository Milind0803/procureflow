package com.procureflow.common;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, boolean cookieSecure, String frontendUrl, String mailFrom, String uploadDir,
                            List<BigDecimal> taxRates, Admin admin, Demo demo, Gemini gemini) {
    public record Jwt(String secret, long accessMinutes, long refreshDays) {}
    public record Admin(String email, String password) {}
    public record Demo(boolean seed, String password) {}
    public record Gemini(String apiKey, String model, String baseUrl) {}
}
