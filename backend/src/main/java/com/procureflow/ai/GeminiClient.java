package com.procureflow.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.procureflow.common.ApiException;
import com.procureflow.common.AppProperties;
import java.time.Duration;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Thin client for the Gemini generateContent REST API. */
@Component
public class GeminiClient {
    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);

    private final AppProperties.Gemini config;
    private final RestClient http;

    public GeminiClient(AppProperties props) {
        this.config = props.gemini();
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(60));
        this.http = RestClient.builder().requestFactory(factory).baseUrl(config.baseUrl()).build();
    }

    public boolean configured() {
        return config.apiKey() != null && !config.apiKey().isBlank();
    }

    /** Returns candidates[0].content exactly as received, so thought signatures survive the next turn. */
    public JsonNode generate(Map<String, Object> body) {
        if (!configured()) throw unavailable("AI is not configured. Set GEMINI_API_KEY.");
        try {
            JsonNode res = http.post().uri("/models/{model}:generateContent", config.model())
                    .header("x-goog-api-key", config.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body).retrieve().body(JsonNode.class);
            JsonNode content = res == null ? null : res.path("candidates").path(0).path("content");
            if (content == null || !content.path("parts").isArray()) throw unavailable("The AI returned no answer.");
            return content;
        } catch (RestClientException e) {
            log.warn("Gemini request failed: {}", e.getClass().getSimpleName());
            throw unavailable("The AI service is unavailable. Try again later.");
        }
    }

    public String extractJson(String prompt, byte[] file, String mimeType, Map<String, Object> schema) {
        return text(generate(Map.of(
                "contents", List.of(Map.of("role", "user", "parts", List.of(
                        Map.of("inlineData", Map.of("mimeType", mimeType, "data", Base64.getEncoder().encodeToString(file))),
                        Map.of("text", prompt)))),
                "generationConfig", Map.of("responseMimeType", "application/json", "responseSchema", schema))));
    }

    public static String text(JsonNode content) {
        StringBuilder out = new StringBuilder();
        content.path("parts").forEach(p -> {
            if (!p.path("thought").asBoolean(false)) out.append(p.path("text").asText(""));
        });
        return out.toString();
    }

    private static ApiException unavailable(String message) {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_UNAVAILABLE", message);
    }
}
