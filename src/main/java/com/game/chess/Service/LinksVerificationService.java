package com.game.chess.Service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Service
public class LinksVerificationService {

    private final RestClient restClient;
    private final String apiKey;
    private final boolean mockMode;

    public LinksVerificationService(
            @Value("${links.api.base-url:https://links.et}") String baseUrl,
            @Value("${links.api.key:}") String apiKey,
            @Value("${links.api.mock-mode:true}") boolean mockMode) {

        this.apiKey = apiKey;
        this.mockMode = mockMode;

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("Content-Type", "application/json")
                .build();
    }

    public Map<String, Object> verifyImage(byte[] imageBytes) {

        if (imageBytes == null || imageBytes.length == 0) {
            throw new IllegalArgumentException(
                    "Receipt image cannot be empty."
            );
        }

        // Safe development/testing mode.
        // No external API request is made.
        if (mockMode) {

            Map<String, Object> result = new LinkedHashMap<>();

            result.put("mode", "MOCK");
            result.put("provider", "UNKNOWN");
            result.put("bankVerified", false);
            result.put("status", "REVIEW_REQUIRED");
            result.put(
                    "message",
                    "Mock verification only. No bank verification was performed."
            );

            return result;
        }

        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "LINKS_ET_API_KEY is not configured."
            );
        }

        String imageBase64 =
                Base64.getEncoder().encodeToString(imageBytes);

        Map<String, Object> request =
                Map.of("imageBase64", imageBase64);

        Map<String, Object> response = restClient.post()
                .uri("/api/verify-image")
                .header("x-api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});

        if (response == null) {
            throw new IllegalStateException(
                    "Links.et returned an empty response."
            );
        }

        Map<String, Object> detected =
                asMap(response.get("detected"));

        Map<String, Object> upstream =
                asMap(response.get("upstream"));

        Map<String, Object> upstreamResult =
                asMap(upstream.get("result"));

        Map<String, Object> receipt =
                asMap(upstreamResult.get("receipt"));

        String detectedProvider =
                normalizeProvider(detected.get("provider"));

        String upstreamProvider =
                normalizeProvider(upstreamResult.get("providerKey"));

        // Prefer the provider returned by the bank verification result.
        String provider = !upstreamProvider.equals("UNKNOWN")
                ? upstreamProvider
                : detectedProvider;

        boolean supportedProvider =
                provider.equals("CBE")
                        || provider.equals("TELEBIRR");

        boolean upstreamAttempted =
                Boolean.TRUE.equals(upstream.get("attempted"));

        boolean upstreamSuccessful =
                Boolean.TRUE.equals(upstreamResult.get("ok"));

        // OCR detection alone is NOT bank verification.
        boolean bankVerified =
                supportedProvider
                        && upstreamAttempted
                        && upstreamSuccessful
                        && !receipt.isEmpty();

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("mode", "REAL");
        result.put("provider", provider);
        result.put("bankVerified", bankVerified);

        result.put(
                "status",
                bankVerified
                        ? "BANK_VERIFIED"
                        : "REVIEW_REQUIRED"
        );

        result.put("detected", detected);
        result.put("upstream", upstream);
        result.put("receipt", receipt);

        result.put(
                "message",
                bankVerified
                        ? "Bank verification succeeded. Deposit details still require validation."
                        : "Bank verification was not completed. Administrator review is required."
        );

        // Preserve the original API error for diagnosis.
        result.put("apiError", response.get("error"));

        return result;
    }

    private Map<String, Object> asMap(Object value) {

        if (value instanceof Map<?, ?> map) {

            Map<String, Object> result = new LinkedHashMap<>();

            map.forEach((key, val) ->
                    result.put(String.valueOf(key), val)
            );

            return result;
        }

        return Map.of();
    }

    private String normalizeProvider(Object value) {

        if (value == null) {
            return "UNKNOWN";
        }

        String provider = value.toString()
                .trim()
                .toUpperCase(Locale.ROOT);

        if (provider.contains("TELEBIRR")) {
            return "TELEBIRR";
        }

        if (provider.equals("CBE")
                || provider.contains("COMMERCIAL BANK OF ETHIOPIA")) {
            return "CBE";
        }

        return "UNKNOWN";
    }
}