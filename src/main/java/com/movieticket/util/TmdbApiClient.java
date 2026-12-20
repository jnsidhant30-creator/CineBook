package com.movieticket.util;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * TmdbApiClient.java — Lightweight HTTP client for TMDB API.
 * 
 * Uses Java 21's built-in HttpClient. All methods are blocking and must be
 * called from a background thread (e.g., SwingWorker).
 * Automatically injects the Bearer token from TmdbConfig.
 */
public class TmdbApiClient {

    private final HttpClient httpClient;

    public TmdbApiClient() {
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_2)
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    /**
     * Thrown when an API request fails.
     */
    public static class TmdbException extends RuntimeException {
        public TmdbException(String message) { super(message); }
        public TmdbException(String message, Throwable cause) { super(message, cause); }
    }

    /**
     * Performs a GET request to the specified endpoint with query parameters.
     * 
     * @param endpoint    The API endpoint path starting with '/' (e.g., "/search/movie").
     * @param queryParams The query string without leading '?' (e.g., "query=Avatar&page=1").
     *                    May be null or empty.
     * @return The JSON response string.
     * @throws TmdbException if the request fails or returns a non-200 status code.
     */
    public String getJson(String endpoint, String queryParams) {
        TmdbConfig config = TmdbConfig.getInstance();
        String primaryBase = config.getBaseUrl();
        String fallbackBase = primaryBase.contains("api.tmdb.org") 
                ? "https://api.themoviedb.org/3" 
                : "https://api.tmdb.org/3";

        try {
            return executeGet(primaryBase, endpoint, queryParams);
        } catch (Exception ex) {
            // Try fallback base URL if network error or timeout occurred
            if (!(ex instanceof TmdbException) || ex.getMessage().contains("connect") || ex.getMessage().contains("timed out")) {
                try {
                    return executeGet(fallbackBase, endpoint, queryParams);
                } catch (Exception fallbackEx) {
                    String safeMsg = fallbackEx.getMessage() != null ? fallbackEx.getMessage().replaceAll("api_key=[^&\\s]+", "api_key=***") : "Unknown network error";
                    throw new TmdbException("Failed to connect to TMDB API across endpoints: " + safeMsg, fallbackEx);
                }
            }
            String safeMsg = ex.getMessage() != null ? ex.getMessage().replaceAll("api_key=[^&\\s]+", "api_key=***") : "Unknown error";
            throw (ex instanceof TmdbException) ? (TmdbException) ex : new TmdbException("TMDB request failed: " + safeMsg, ex);
        }
    }

    private String executeGet(String baseUrl, String endpoint, String queryParams) {
        TmdbConfig config = TmdbConfig.getInstance();
        String urlString = baseUrl + endpoint;
        
        if (queryParams != null && !queryParams.isBlank()) {
            urlString += "?" + queryParams + "&api_key=" + config.getApiKey();
        } else {
            urlString += "?api_key=" + config.getApiKey();
        }

        // Clean any unencoded illegal characters for java.net.URI (e.g. pipe '|' or spaces)
        urlString = urlString.replace("|", "%7C").replace(" ", "%20");

        int attempts = 0;
        while (attempts < 2) {
            attempts++;
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(urlString))
                        .timeout(Duration.ofSeconds(10))
                        .header("Accept", "application/json")
                        .GET()
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

                int statusCode = response.statusCode();
                if (statusCode == 200) {
                    return response.body();
                } else if (statusCode == 401) {
                    throw new TmdbException("TMDB API Error: Unauthorized (401). Please check your API token.");
                } else if (statusCode == 404) {
                    throw new TmdbException("TMDB API Error: Resource not found (404).");
                } else if (statusCode == 429) {
                    if (attempts < 2) {
                        try { Thread.sleep(600); } catch (InterruptedException cancelled) { Thread.currentThread().interrupt(); throw new TmdbException("Cancelled"); }
                        continue;
                    }
                    throw new TmdbException("TMDB API Error: Rate limit exceeded (429). Please try again later.");
                } else {
                    throw new TmdbException("TMDB API Error: Unexpected status code " + statusCode + ".");
                }
            } catch (InterruptedException cancelled) {
                Thread.currentThread().interrupt();
                throw new TmdbException("Cancelled");
            } catch (TmdbException e) {
                throw e;
            } catch (Exception e) {
                if (attempts < 2) {
                    try { Thread.sleep(300); } catch (InterruptedException cancelled) { Thread.currentThread().interrupt(); throw new TmdbException("Cancelled"); }
                    continue;
                }
                String safeMsg = e.getMessage() != null ? e.getMessage().replaceAll("api_key=[^&\\s]+", "api_key=***") : "Unknown network error";
                throw new TmdbException("Failed to connect to TMDB API: " + safeMsg, e);
            }
        }
        throw new TmdbException("Failed to complete TMDB request after retries.");
    }

    /**
     * Performs a GET request to the specified endpoint without additional query parameters.
     * 
     * @param endpoint The API endpoint path starting with '/' (e.g., "/movie/popular").
     * @return The JSON response string.
     * @throws TmdbException if the request fails or returns a non-200 status code.
     */
    public String getJson(String endpoint) {
        return getJson(endpoint, null);
    }
}
