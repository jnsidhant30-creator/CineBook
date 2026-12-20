package com.movieticket.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.movieticket.model.Movie;
import com.movieticket.util.MovieTrailerService;
import com.movieticket.util.TmdbApiClient;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Optional TMDB enrichment is always intersected with local movie identities. */
class AssistantMetadata {
    record Details(String overview, String director, String cast, String trailer) {}
    private static class Lazy { static final TmdbApiClient CLIENT = new TmdbApiClient(); }

    JsonNode fetch(String path, String params) throws IOException {
        try {
            return KieApiService.JSON.readTree(Lazy.CLIENT.getJson(path, params));
        } catch (RuntimeException e) {
            throw new IOException("TMDB unavailable");
        }
    }

    Set<Integer> credits(String name, boolean director) throws IOException {
        Set<Integer> ids = new HashSet<>();
        var people = fetch("/search/person", "query=" + URLEncoder.encode(name, StandardCharsets.UTF_8));
        for (var person : people.path("results")) {
            int id = person.path("id").asInt();
            if (id <= 0 || !person.path("name").asText().equalsIgnoreCase(name)) continue;
            var credits = fetch("/person/" + id + "/movie_credits", "language=en-US");
            for (var item : credits.path(director ? "crew" : "cast")) {
                if (!director || "Director".equals(item.path("job").asText())) ids.add(item.path("id").asInt());
            }
            break;
        }
        return ids;
    }

    Set<Integer> generalAudience() throws IOException {
        Set<Integer> ids = new HashSet<>();
        var titles = fetch("/discover/movie", "certification_country=US&certification=G&include_adult=false&sort_by=popularity.desc");
        for (var title : titles.path("results")) ids.add(title.path("id").asInt());
        return ids;
    }

    Details details(Movie movie, boolean hindi) throws IOException {
        var item = fetch("/movie/" + movie.getTmdbId(),
                "append_to_response=credits,videos&language=" + (hindi ? "hi-IN" : "en-US"));
        if (item.path("id").asInt() != movie.getTmdbId()) throw new IOException("Incorrect title");
        String director = "";
        String trailer = null;
        List<String> cast = new ArrayList<>();
        for (var actor : item.at("/credits/cast")) {
            if (cast.size() == 5) break;
            cast.add(actor.path("name").asText());
        }
        for (var crew : item.at("/credits/crew")) {
            if ("Director".equals(crew.path("job").asText())) director = crew.path("name").asText();
        }
        for (var video : item.at("/videos/results")) {
            if ("YouTube".equals(video.path("site").asText()) && "Trailer".equals(video.path("type").asText())
                    && video.path("official").asBoolean() && video.path("key").asText().matches("[\\w-]{11}")) {
                trailer = video.path("key").asText();
                break;
            }
        }
        RecommendationScoringService.remember(movie.getTmdbId(),cast,director);
        return new Details(item.path("overview").asText(""), director, String.join(", ", cast), trailer);
    }

    static String localTrailer(Movie movie) {
        String year = movie.getReleaseDate() == null ? null : movie.getReleaseDate().toString().substring(0,4);
        String url = MovieTrailerService.getInstance().getTrailerUrl(movie.getTitle(), year);
        return url != null && url.matches("https://www\\.youtube\\.com/watch\\?v=[\\w-]{11}")
                ? url.substring(url.length() - 11) : null;
    }
}
