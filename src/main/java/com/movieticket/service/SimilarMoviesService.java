package com.movieticket.service;

import com.movieticket.model.Movie;

import java.util.*;
import java.util.stream.Collectors;

public class SimilarMoviesService {

    public List<Movie> getSimilarMovies(Movie currentMovie, List<Movie> allActiveMovies) {
        if (currentMovie == null || allActiveMovies == null || allActiveMovies.isEmpty()) {
            return new ArrayList<>();
        }

        List<MovieScore> scoredMovies = new ArrayList<>();
        
        Set<String> targetGenres = extractSet(currentMovie.getGenre());
        String targetLanguage = currentMovie.getLanguage() != null ? currentMovie.getLanguage().trim() : "";
        double targetRating = currentMovie.getRating() != null ? currentMovie.getRating().doubleValue() : 0.0;
        int targetRuntime = currentMovie.getDuration();

        for (Movie candidate : allActiveMovies) {
            // Exclude current movie
            if (candidate.getMovieId() == currentMovie.getMovieId() || 
                candidate.getTitle().equalsIgnoreCase(currentMovie.getTitle())) {
                continue;
            }

            int score = 0;
            
            // Score based on Genre
            Set<String> candidateGenres = extractSet(candidate.getGenre());
            int sharedGenres = 0;
            for (String g : candidateGenres) {
                if (targetGenres.contains(g)) {
                    sharedGenres++;
                }
            }
            if (sharedGenres > 0) {
                score += sharedGenres * 10; // High weight for genre match
            }

            // Score based on Language
            if (!targetLanguage.isEmpty() && targetLanguage.equalsIgnoreCase(candidate.getLanguage())) {
                score += 5; // Medium weight for language match
            }

            // Score based on Rating (similar rating within 1.0)
            double candRating = candidate.getRating() != null ? candidate.getRating().doubleValue() : 0.0;
            if (Math.abs(targetRating - candRating) <= 1.0 && candRating > 0) {
                score += 2;
            }

            // Score based on Runtime (similar runtime within 20 mins)
            if (Math.abs(targetRuntime - candidate.getDuration()) <= 20) {
                score += 2;
            }
            
            // Add slight bump for higher rated movies as a tie-breaker
            score += (int) candRating;

            scoredMovies.add(new MovieScore(candidate, score));
        }

        // Sort by score descending
        scoredMovies.sort((a, b) -> Integer.compare(b.score, a.score));

        // Get top 6
        List<Movie> results = scoredMovies.stream()
                .filter(ms -> ms.score > 0) // Must have at least some similarity
                .limit(6)
                .map(ms -> ms.movie)
                .collect(Collectors.toList());
                
        // Fallback: If not enough matches, just pick some top-rated active movies
        if (results.size() < 4) {
            List<Movie> fallback = allActiveMovies.stream()
                .filter(m -> m.getMovieId() != currentMovie.getMovieId())
                .sorted((m1, m2) -> Double.compare(
                        m2.getRating() != null ? m2.getRating().doubleValue() : 0.0,
                        m1.getRating() != null ? m1.getRating().doubleValue() : 0.0
                ))
                .collect(Collectors.toList());
                
            for (Movie m : fallback) {
                if (results.size() >= 6) break;
                if (!results.contains(m)) {
                    results.add(m);
                }
            }
        }

        return results;
    }

    private Set<String> extractSet(String commaSeparated) {
        if (commaSeparated == null || commaSeparated.trim().isEmpty()) {
            return new HashSet<>();
        }
        return Arrays.stream(commaSeparated.split(","))
                .map(String::trim)
                .map(String::toLowerCase)
                .collect(Collectors.toSet());
    }

    private static class MovieScore {
        Movie movie;
        int score;

        MovieScore(Movie movie, int score) {
            this.movie = movie;
            this.score = score;
        }
    }
}
