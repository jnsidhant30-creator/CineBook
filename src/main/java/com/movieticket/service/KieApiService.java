package com.movieticket.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public class KieApiService {

    private static final String BASE_URL = "https://api.kie.ai";
    private final HttpClient httpClient;

    public KieApiService() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    private String getApiKey() {
        String apiKey = System.getenv("KIE_API_KEY");
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new IllegalStateException("Configuration error: KIE_API_KEY must be configured in the environment.");
        }
        return apiKey;
    }

    public boolean hasSufficientCredits() {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BASE_URL + "/api/v1/chat/credit"))
                    .header("Authorization", "Bearer " + getApiKey())
                    .header("Content-Type", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            // Anything other than 402 or 401 is generally "optimistically sufficient" for the UI to proceed
            // 402 means payment required
            return response.statusCode() != 402 && response.statusCode() != 401;
        } catch (Exception e) {
            return false;
        }
    }

    public HttpResponse<String> sendChatCompletion(String jsonBody) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + "/v1/chat/completions"))
                .header("Authorization", "Bearer " + getApiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    public String testCreditEndpoint() {
        String apiKey = getApiKey();
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BASE_URL + "/api/v1/chat/credit"))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            int statusCode = response.statusCode();

            if (statusCode >= 200 && statusCode < 300) {
                return "Success (" + statusCode + "): " + response.body();
            } else if (statusCode == 401) {
                return "Error (401): Unauthorized/Invalid API Key.";
            } else if (statusCode == 402) {
                return "Error (402): Insufficient credits.";
            } else if (statusCode == 429) {
                return "Error (429): Rate limit exceeded.";
            } else if (statusCode >= 500) {
                return "Error (" + statusCode + "): KIE server error. Response: " + response.body();
            } else {
                return "Error (" + statusCode + "): Unexpected response. Response: " + response.body();
            }
        } catch (Exception e) {
            return "Exception occurred while calling KIE API: " + e.getMessage();
        }
    }
}
