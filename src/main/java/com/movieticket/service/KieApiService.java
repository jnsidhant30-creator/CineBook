package com.movieticket.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.core.*;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.function.Supplier;

/** Only structured requests to the configured Kie model. Never echo a provider body or header. */
public final class KieApiService {
    static final ObjectMapper JSON = new ObjectMapper(JsonFactory.builder()
            .streamReadConstraints(StreamReadConstraints.builder().maxNestingDepth(20)
                    .maxStringLength(65536).maxNumberLength(24).build()).build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .setSerializationInclusion(JsonInclude.Include.NON_NULL);
    private static final String MODEL = "gpt-5-2";
    private static final URI ENDPOINT = URI.create("https://api.kie.ai/" + MODEL + "/v1/chat/completions");
    private static class Client {
        static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    }
    record Reply(int status, String body) {}
    interface Transport { Reply send(HttpRequest request) throws IOException, InterruptedException; }
    private final Supplier<String> key;
    private final Transport transport;

    public KieApiService() {
        this(() -> System.getenv("KIE_API_KEY"), request -> {
            var response = Client.HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            return new Reply(response.statusCode(), response.body());
        });
    }

    KieApiService(Supplier<String> key, Transport transport) {
        this.key = key;
        this.transport = transport;
    }

    static final class Failure extends Exception {
        Failure(String message) { super(message); }
    }

    private static Failure error(int status) {
        return new Failure(switch (status) {
            case 401, 403 -> "Kie rejected access (" + status + "). Check KIE_API_KEY.";
            case 402 -> "Kie credits unavailable.";
            case 429 -> "Kie rate limit reached. Retry later.";
            case 408, 504 -> "Kie timed out.";
            default -> "Kie unavailable (HTTP " + status + ").";
        });
    }

    String complete(String instruction, String input) throws Failure, InterruptedException {
        String token = key.get();
        if (token == null || token.isBlank()) throw new Failure("KIE_API_KEY is missing.");
        try {
            String body = JSON.writeValueAsString(Map.of("model", MODEL, "stream", false, "reasoning_effort", "low", "messages", List.of(
                    Map.of("role","system","content",instruction), Map.of("role","user","content",input))));
            HttpRequest request = HttpRequest.newBuilder(ENDPOINT).timeout(Duration.ofSeconds(22))
                    .header("Authorization", "Bearer " + token.trim()).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            long started = System.nanoTime();
            for (int attempt = 0; ; attempt++) {
                if (Thread.interrupted()) throw new InterruptedException();
                Reply reply = transport.send(request);
                int status = reply.status();
                JsonNode root = null;
                if (status == 200) {
                    if (reply.body() == null || reply.body().isBlank()) throw new Failure("Kie returned an empty reply.");
                    if (reply.body().length() > 131072) throw new Failure("Kie reply too large.");
                    root = JSON.readTree(reply.body());
                    status = root.path("code").asInt(200);
                }
                if (attempt == 0 && System.nanoTime() - started < Duration.ofSeconds(4).toNanos()
                        && (status == 500 || status == 502 || status == 503)) {
                    Thread.sleep(400);
                    continue;
                }
                if (status != 200) throw error(status);
                String text = root.at("/choices/0/message/content").textValue();
                if (text == null || text.isBlank() || text.length() > 4096) throw new Failure("Invalid Kie reply.");
                return unwrap(text);
            }
        } catch (HttpTimeoutException e) {
            throw new Failure("Kie timed out.");
        } catch (JsonProcessingException e) {
            throw new Failure("Invalid Kie JSON.");
        } catch (IOException e) {
            throw new Failure("Cannot connect to Kie.");
        } catch (IllegalArgumentException e) {
            throw new Failure("Invalid Kie configuration.");
        }
    }

    // Some Kie responses enclose the entire completion in a tag or Markdown fence.
    // This is plain text. Never parse XML, follow links or extract arbitrary JSON substrings.
    static String unwrap(String completion) {
        String text = completion.strip();
        var wrapper = java.util.regex.Pattern.compile("(?s)<([A-Za-z]{1,16})>(.*)</\\1>").matcher(text);
        if (wrapper.matches()) text = wrapper.group(2).strip();
        if (text.startsWith("```") && text.endsWith("```") && text.length() >= 6)
            text = text.substring(3, text.length()-3).replaceFirst("(?i)^json\\s*", "").strip();
        return text;
    }

    public String testChatEndpoint() {
        try {
            return "READY".equals(complete("Return READY only.", "Connectivity check"))
                    ? "Success. Chat endpoint responded." : "Unexpected chat reply.";
        } catch (Failure e) {
            return e.getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "Cancelled.";
        }
    }
}
