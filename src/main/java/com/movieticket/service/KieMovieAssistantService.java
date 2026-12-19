package com.movieticket.service;

import com.movieticket.dao.MovieDAO;
import com.movieticket.model.Movie;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class KieMovieAssistantService {

    private final KieApiService apiService;
    private final MovieDAO movieDAO;
    private static final String MODEL_NAME = "gemini-3-pro";
    private final List<Map<String, String>> conversationHistory;

    public KieMovieAssistantService() {
        this.apiService = new KieApiService();
        this.movieDAO = new MovieDAO();
        this.conversationHistory = new ArrayList<>();
    }

    public void clearHistory() {
        this.conversationHistory.clear();
    }

    public String askAssistant(String userPrompt) {
        if (!apiService.hasSufficientCredits()) {
            return "AI service credits are currently unavailable. Please try again later.";
        }

        try {
            String context = buildMovieContext();
            String systemInstruction = "You are CineBook's AI movie assistant. " +
                    "Follow these STRICT rules:\n" +
                    "1. CineBook's supplied movie catalog is the authoritative catalog for CineBook recommendations.\n" +
                    "2. Never invent a CineBook movie.\n" +
                    "3. Never claim a movie exists in CineBook unless it exists in the supplied catalog.\n" +
                    "4. Never invent CineBook showtimes.\n" +
                    "5. Never invent theatre names.\n" +
                    "6. Never invent ticket prices.\n" +
                    "7. Never invent seat availability.\n" +
                    "8. Never invent booking information.\n" +
                    "9. Never invent CinePoints balances.\n" +
                    "10. Never invent coupon availability.\n" +
                    "11. Never claim that a movie is currently showing unless CineBook data actually confirms it.\n" +
                    "12. If the available CineBook catalog does not satisfy the user's request, clearly explain that.\n" +
                    "13. General movie knowledge may be used only when it does not conflict with CineBook's supplied data.\n" +
                    "14. Do not perform bookings through AI.\n" +
                    "15. Do not modify database records through AI.\n" +
                    "16. Do not call payment services.\n" +
                    "17. Do not expose internal database credentials.\n" +
                    "18. Do not expose KIE_API_KEY.\n\n" +
                    "When recommending movies, you MUST format the title as a markdown link using the movie ID like this: `[Movie Title](movie:ID)`.\n" +
                    "Example: `[Interstellar](movie:12)`\n\n" +
                    "Be concise, friendly, and structure recommendations clearly.\n\n" +
                    "CINEBOOK MOVIE CATALOG:\n" + context;

            // Escaping quotes in system instruction
            String safeSystemInstruction = systemInstruction.replace("\"", "\\\"").replace("\n", "\\n");

            // Add user prompt to history
            Map<String, String> userMsg = new HashMap<>();
            userMsg.put("role", "user");
            userMsg.put("content", userPrompt.replace("\"", "\\\"").replace("\n", "\\n"));
            conversationHistory.add(userMsg);

            // Constructing standard OpenAI chat completions JSON manually to avoid dependencies
            StringBuilder messagesJson = new StringBuilder();
            messagesJson.append("{\"role\": \"system\", \"content\": \"").append(safeSystemInstruction).append("\"}");
            
            for (Map<String, String> msg : conversationHistory) {
                messagesJson.append(",");
                messagesJson.append("{\"role\": \"").append(msg.get("role")).append("\", \"content\": \"").append(msg.get("content")).append("\"}");
            }

            String jsonPayload = "{" +
                    "\"model\": \"" + MODEL_NAME + "\"," +
                    "\"messages\": [" + messagesJson.toString() + "]" +
                    "}";

            HttpResponse<String> response = apiService.sendChatCompletion(jsonPayload);
            int statusCode = response.statusCode();
            String responseBody = response.body();

            if (statusCode == 200) {
                String extracted = extractContentFromJson(responseBody);
                
                // Add AI response to history
                Map<String, String> aiMsg = new HashMap<>();
                aiMsg.put("role", "assistant");
                aiMsg.put("content", extracted.replace("\"", "\\\"").replace("\n", "\\n"));
                conversationHistory.add(aiMsg);
                
                // Keep history bounded (e.g., max 10 user/assistant pairs = 20 messages)
                if (conversationHistory.size() > 20) {
                    conversationHistory.remove(0);
                    conversationHistory.remove(0); // keep user/assistant pairs balanced
                }
                
                return extracted;
            } else if (statusCode == 401) {
                return "Error: Authentication failed with the AI service. Please check configuration.";
            } else if (statusCode == 402) {
                return "AI service credits are currently unavailable.";
            } else if (statusCode == 429) {
                return "The AI service is currently receiving too many requests. Please try again in a moment.";
            } else if (statusCode >= 500) {
                return "The AI service is temporarily unavailable (Server Error " + statusCode + "). Please try again later.";
            } else {
                return "Unexpected error occurred (Status " + statusCode + ").";
            }
        } catch (Exception e) {
            return "Failed to connect to the AI service: " + e.getMessage();
        }
    }

    private String buildMovieContext() {
        // Limit to 50 active movies to keep prompt size manageable
        List<Movie> activeMovies = movieDAO.getActiveMovies(50);
        StringBuilder sb = new StringBuilder();
        if (activeMovies.isEmpty()) {
            sb.append("No active movies are currently listed in CineBook.\n");
        } else {
            for (int i = 0; i < activeMovies.size(); i++) {
                Movie m = activeMovies.get(i);
                sb.append(i + 1).append(". ").append(m.getTitle()).append("\n")
                  .append("   ID: ").append(m.getMovieId()).append("\n")
                  .append("   Genre: ").append(m.getGenre() != null ? m.getGenre() : "Unknown").append("\n")
                  .append("   Language: ").append(m.getLanguage() != null ? m.getLanguage() : "Unknown").append("\n")
                  .append("   Duration: ").append(m.getDuration() > 0 ? m.getDuration() + " min" : "Unknown duration").append("\n")
                  .append("   Rating: ").append(m.getRating() != null ? m.getRating().toPlainString() : "Unknown").append("\n");
                
                if (m.getReleaseDate() != null) {
                    sb.append("   Year: ").append(m.getReleaseDate().toLocalDate().getYear()).append("\n");
                }
                
                sb.append("\n");
            }
        }
        return sb.toString();
    }

    /**
     * Extracts the text from `{"message":{"content":"extracted text"}}` manually
     * to avoid pulling in external JSON parsing dependencies unnecessarily.
     */
    private String extractContentFromJson(String json) {
        try {
            // Find "content": "..."
            // Using a simple index of search to avoid complex regex failing on escaped quotes
            String contentKey = "\"content\":\"";
            int contentIndex = json.indexOf(contentKey);
            if (contentIndex == -1) {
                // Try with spaces
                contentKey = "\"content\": \"";
                contentIndex = json.indexOf(contentKey);
            }

            if (contentIndex != -1) {
                int startIndex = contentIndex + contentKey.length();
                // Find the ending quote of the content string, being careful of escaped quotes
                int endIndex = startIndex;
                while (endIndex < json.length()) {
                    if (json.charAt(endIndex) == '\"' && json.charAt(endIndex - 1) != '\\') {
                        break;
                    }
                    endIndex++;
                }

                if (endIndex < json.length()) {
                    String extracted = json.substring(startIndex, endIndex);
                    // Unescape standard JSON string escapes
                    extracted = extracted.replace("\\n", "\n")
                                         .replace("\\\"", "\"")
                                         .replace("\\t", "\t")
                                         .replace("\\r", "\r")
                                         .replace("\\\\", "\\");
                    return extracted;
                }
            }
            return "Received an unexpected response format from the AI.";
        } catch (Exception e) {
            return "Failed to parse AI response: " + e.getMessage();
        }
    }

    public com.movieticket.model.MovieSearchCriteria parseSearchCriteria(String userPrompt, String previousCriteriaJson) {
        if (!apiService.hasSufficientCredits()) {
            return null;
        }

        try {
            String systemInstruction = "You convert natural language movie searches into a strict flat JSON object.\n" +
                    "Allowed keys: genre, language, minRating, maxRating, minYear, maxYear, minDuration, maxDuration, keyword, similarityKeyword.\n" +
                    "Values should be strings or numbers. Do NOT return nulls, just omit the key if not applicable.\n" +
                    "If previous criteria is provided, update it with the new user request. Keep previous criteria unless overridden. Do not include markdown codeblocks, only output raw JSON.\n" +
                    "Previous Criteria: " + (previousCriteriaJson != null ? previousCriteriaJson : "{}") + "\n" +
                    "Output ONLY valid JSON.";

            String safeSystemInstruction = systemInstruction.replace("\"", "\\\"").replace("\n", "\\n");
            
            String jsonPayload = "{" +
                    "\"model\": \"" + MODEL_NAME + "\"," +
                    "\"messages\": [" +
                    "{\"role\": \"system\", \"content\": \"" + safeSystemInstruction + "\"}," +
                    "{\"role\": \"user\", \"content\": \"" + userPrompt.replace("\"", "\\\"").replace("\n", "\\n") + "\"}" +
                    "]}";

            HttpResponse<String> response = apiService.sendChatCompletion(jsonPayload);
            if (response.statusCode() == 200) {
                String extracted = extractContentFromJson(response.body());
                return buildCriteriaFromJson(extracted);
            }
        } catch (Exception e) {
            System.err.println("AI Search Parsing Error: " + e.getMessage());
        }
        return null;
    }

    public com.movieticket.model.MovieSearchCriteria buildCriteriaFromJson(String json) {
        com.movieticket.model.MovieSearchCriteria criteria = new com.movieticket.model.MovieSearchCriteria();
        criteria.setGenre(extractJsonString(json, "genre"));
        criteria.setLanguage(extractJsonString(json, "language"));
        criteria.setKeyword(extractJsonString(json, "keyword"));
        criteria.setSimilarityKeyword(extractJsonString(json, "similarityKeyword"));
        
        String minR = extractJsonNumber(json, "minRating");
        if (minR != null) criteria.setMinRating(new java.math.BigDecimal(minR));
        
        String maxR = extractJsonNumber(json, "maxRating");
        if (maxR != null) criteria.setMaxRating(new java.math.BigDecimal(maxR));
        
        String minY = extractJsonNumber(json, "minYear");
        if (minY != null) criteria.setMinYear(Integer.parseInt(minY));
        
        String maxY = extractJsonNumber(json, "maxYear");
        if (maxY != null) criteria.setMaxYear(Integer.parseInt(maxY));
        
        String minD = extractJsonNumber(json, "minDuration");
        if (minD != null) criteria.setMinDuration(Integer.parseInt(minD));
        
        String maxD = extractJsonNumber(json, "maxDuration");
        if (maxD != null) criteria.setMaxDuration(Integer.parseInt(maxD));
        
        criteria.validate();
        return criteria;
    }

    private String extractJsonString(String json, String key) {
        Pattern pattern = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]+)\"");
        Matcher matcher = pattern.matcher(json);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    private String extractJsonNumber(String json, String key) {
        Pattern pattern = Pattern.compile("\"" + key + "\"\\s*:\\s*([0-9.]+)");
        Matcher matcher = pattern.matcher(json);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    public String criteriaToJson(com.movieticket.model.MovieSearchCriteria criteria) {
        if (criteria == null) return "{}";
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        if (criteria.getGenre() != null) { sb.append("\"genre\":\"").append(criteria.getGenre()).append("\""); first = false; }
        if (criteria.getLanguage() != null) { if (!first) sb.append(","); sb.append("\"language\":\"").append(criteria.getLanguage()).append("\""); first = false; }
        if (criteria.getKeyword() != null) { if (!first) sb.append(","); sb.append("\"keyword\":\"").append(criteria.getKeyword()).append("\""); first = false; }
        if (criteria.getSimilarityKeyword() != null) { if (!first) sb.append(","); sb.append("\"similarityKeyword\":\"").append(criteria.getSimilarityKeyword()).append("\""); first = false; }
        if (criteria.getMinRating() != null) { if (!first) sb.append(","); sb.append("\"minRating\":").append(criteria.getMinRating()); first = false; }
        if (criteria.getMaxRating() != null) { if (!first) sb.append(","); sb.append("\"maxRating\":").append(criteria.getMaxRating()); first = false; }
        if (criteria.getMinYear() != null) { if (!first) sb.append(","); sb.append("\"minYear\":").append(criteria.getMinYear()); first = false; }
        if (criteria.getMaxYear() != null) { if (!first) sb.append(","); sb.append("\"maxYear\":").append(criteria.getMaxYear()); first = false; }
        if (criteria.getMinDuration() != null) { if (!first) sb.append(","); sb.append("\"minDuration\":").append(criteria.getMinDuration()); first = false; }
        if (criteria.getMaxDuration() != null) { if (!first) sb.append(","); sb.append("\"maxDuration\":").append(criteria.getMaxDuration()); }
        sb.append("}");
        return sb.toString();
    }
}
