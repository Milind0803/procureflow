package com.procureflow;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procureflow.ai.GeminiClient;
import com.procureflow.common.ApiException;
import com.procureflow.common.AppProperties;
import com.procureflow.invoice.InvoiceExtractor;
import com.procureflow.security.JwtService;
import io.jsonwebtoken.JwtException;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SecurityAndAiTest {

    private static AppProperties props(String secret, long minutes) {
        return new AppProperties(new AppProperties.Jwt(secret, minutes, 7), false, "http://localhost", "a@b.c",
                "uploads", java.util.List.of(), null, null, new AppProperties.Gemini("", "test-model", "http://localhost:1"));
    }

    private static final String SECRET = "unit-test-secret-0123456789-abcdefghijklmnop";

    @Test
    void tokenRoundTrip() {
        JwtService jwt = new JwtService(props(SECRET, 5));
        assertEquals(42L, jwt.verify(jwt.issue(42L)));
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService jwt = new JwtService(props(SECRET, -1));
        assertThrows(JwtException.class, () -> jwt.verify(jwt.issue(1L)));
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String foreign = new JwtService(props("another-secret-0123456789-abcdefghijklmnop", 5)).issue(1L);
        assertThrows(JwtException.class, () -> new JwtService(props(SECRET, 5)).verify(foreign));
    }

    @Test
    void weakSecretStopsStartup() {
        assertThrows(Exception.class, () -> new JwtService(props("short", 5)));
    }

    @Test
    void missingApiKeyGivesServiceUnavailable() {
        ApiException e = assertThrows(ApiException.class,
                () -> new GeminiClient(props(SECRET, 5)).generate(Map.of()));
        assertEquals(503, e.status().value());
    }

    @Test
    void failedExtractionFallsBackToManualEntry() {
        GeminiClient gemini = mock(GeminiClient.class);
        when(gemini.configured()).thenReturn(true);
        when(gemini.extractJson(any(), any(), any(), any())).thenReturn("this is not json");
        assertTrue(new InvoiceExtractor(gemini, new ObjectMapper()).extract(new byte[0], "application/pdf").isEmpty());
    }
}
