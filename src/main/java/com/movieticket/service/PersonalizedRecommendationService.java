package com.movieticket.service;

import com.movieticket.dao.BookingDAO;
import com.movieticket.dao.FavoriteDAO;
import com.movieticket.dao.MovieDAO;
import com.movieticket.dao.ShowDAO;
import com.movieticket.dao.WatchlistDAO;
import com.movieticket.model.Booking;
import com.movieticket.model.Movie;
import com.movieticket.model.Show;

import java.util.*;
import java.util.stream.Collectors;

public class PersonalizedRecommendationService {

    private final FavoriteDAO favoriteDAO;
    private final WatchlistDAO watchlistDAO;
    private final BookingDAO bookingDAO;
    private final ShowDAO showDAO;
    private final MovieDAO movieDAO;

    public PersonalizedRecommendationService() {
        this.favoriteDAO = new FavoriteDAO();
        this.watchlistDAO = new WatchlistDAO();
        this.bookingDAO = new BookingDAO();
        this.showDAO = new ShowDAO();
        this.movieDAO = new MovieDAO();
    }

    public List<Movie> getPersonalizedRecommendations(int userId, List<Movie> activeMovies) {
        if (userId <= 0) {
            return fallback(activeMovies);
        }

        // 1. Gather User's Movies (Favorites, Watchlist, Bookings)
        Set<Integer> userMovieIds = new HashSet<>();
        List<Movie> userMovies = new ArrayList<>();

        List<Movie> favorites = favoriteDAO.getUserFavorites(userId);
        for (Movie m : favorites) {
            if (userMovieIds.add(m.getMovieId())) {
                userMovies.add(m);
            }
        }

        List<Movie> watchlist = watchlistDAO.getUserWatchlist(userId);
        for (Movie m : watchlist) {
            if (userMovieIds.add(m.getMovieId())) {
                userMovies.add(m);
            }
        }

        Set<Integer> bookedMovieIds = new HashSet<>();
        List<Booking> bookings = bookingDAO.getBookingsByUser(userId);
        for (Booking b : bookings) {
            if ("CONFIRMED".equalsIgnoreCase(b.getStatus())) {
                Optional<Show> showOpt = showDAO.getShowById(b.getShowId());
                if (showOpt.isPresent()) {
                    int movieId = showOpt.get().getMovieId();
                    bookedMovieIds.add(movieId);
                    if (userMovieIds.add(movieId)) {
                        Optional<Movie> mOpt = movieDAO.getMovieById(movieId);
                        mOpt.ifPresent(userMovies::add);
                    }
                }
            }
        }

        // If no history, return fallback
        if (userMovies.isEmpty()) {
            return fallback(activeMovies);
        }

        // 2. Identify relevant movie characteristics (Genre/Language)
        Map<String, Integer> genreScores = new HashMap<>();
        Map<String, Integer> languageScores = new HashMap<>();

        for (Movie m : userMovies) {
            if (m.getGenre() != null) {
                for (String g : m.getGenre().split(",")) {
                    String cleanG = g.trim();
                    genreScores.put(cleanG, genreScores.getOrDefault(cleanG, 0) + 1);
                }
            }
            if (m.getLanguage() != null) {
                String cleanL = m.getLanguage().trim();
                languageScores.put(cleanL, languageScores.getOrDefault(cleanL, 0) + 1);
            }
        }

        // 3. Score all active movies
        List<MovieScore> scoredMovies = new ArrayList<>();
        for (Movie active : activeMovies) {
            int score = 0;
            
            // Exclude or severely penalize already booked movies
            if (bookedMovieIds.contains(active.getMovieId())) {
                continue; 
            }

            // Score based on Genre match
            if (active.getGenre() != null) {
                for (String g : active.getGenre().split(",")) {
                    score += genreScores.getOrDefault(g.trim(), 0) * 2; 
                }
            }

            // Score based on Language match
            if (active.getLanguage() != null) {
                score += languageScores.getOrDefault(active.getLanguage().trim(), 0);
            }

            // Small boost for rating
            if (active.getRating() != null) {
                score += active.getRating().intValue();
            }

            scoredMovies.add(new MovieScore(active, score));
        }

        // 4. Sort and return
        scoredMovies.sort((a, b) -> Integer.compare(b.score, a.score));

        return scoredMovies.stream()
                .map(ms -> ms.movie)
                .collect(Collectors.toList());
    }

    private List<Movie> fallback(List<Movie> activeMovies) {
        if (activeMovies == null) return new ArrayList<>();
        List<Movie> shuffled = new ArrayList<>(activeMovies);
        Collections.shuffle(shuffled);
        return shuffled;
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
