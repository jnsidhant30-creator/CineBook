package com.movieticket.model;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** No private information is kept in the catalog snapshot. */
public final class RecommendationData {
    private RecommendationData() {}

    public enum Category {
        FOR_YOU("Recommended for You"), LIKED("Because You Liked"), TRENDING("Trending Movies"),
        TOP("Top Rated Movies"), NEW("New Releases"), AVAILABLE("Available to Book"),
        EXPLORE("Explore More"), SOON("Coming Soon"), SIMILAR("Similar Movies"), HISTORY("Booking History");
        private final String label;
        Category(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    public enum Kind { FAVORITE, WATCHLIST, BOOKED, VERIFIED, VIEW, CANCELLED }
    public record Signal(Movie movie, Kind kind, LocalDate date) {}
    public record Profile(String genres, String languages, List<Signal> signals) {
        public static final Profile EMPTY = new Profile(null, null, List.of());
        public Profile { signals = List.copyOf(signals); }
        public boolean contains(int id, Kind kind) {
            return signals.stream().anyMatch(s -> s.kind == kind && s.movie.getMovieId() == id);
        }
    }
    public record Catalog(List<Movie> movies, Map<Integer,Integer> localBookings) {
        public Catalog { movies = List.copyOf(movies); localBookings = Map.copyOf(localBookings); }
    }
    public record Page(List<RecommendedMovie> items, Set<Integer> available, Profile profile, boolean offline) {
        public Page { items = List.copyOf(items); available = Set.copyOf(available); }
    }
}
