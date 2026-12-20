package com.movieticket.dao;

import com.movieticket.model.Movie;
import com.movieticket.model.RecommendationData.*;
import com.movieticket.model.UserPreference;
import com.movieticket.util.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class RecommendationDAO {

    public UserPreference getUserPreference(int userId) {
        String query = "SELECT * FROM user_preferences WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            
            stmt.setInt(1, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    UserPreference pref = new UserPreference();
                    pref.setUserId(rs.getInt("user_id"));
                    pref.setPreferredGenres(rs.getString("preferred_genres"));
                    pref.setPreferredLanguages(rs.getString("preferred_languages"));
                    return pref;
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public boolean saveUserPreference(UserPreference pref) {
        String query = "INSERT INTO user_preferences (user_id, preferred_genres, preferred_languages) " +
                       "VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE " +
                       "preferred_genres = VALUES(preferred_genres), " +
                       "preferred_languages = VALUES(preferred_languages)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
            
            stmt.setInt(1, pref.getUserId());
            stmt.setString(2, pref.getPreferredGenres());
            stmt.setString(3, pref.getPreferredLanguages());
            boolean changed = stmt.executeUpdate() > 0;
            if (changed) com.movieticket.util.RecommendationService.userChanged(pref.getUserId());
            return changed;
            
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return false;
    }

    // Share a single read-only connection for a page load. Concurrent workers have separate scopes.
    private static final class ReadScope { Connection db; }
    private final ThreadLocal<ReadScope> scope = new ThreadLocal<>();
    @FunctionalInterface public interface Query<T> { T read() throws SQLException; }

    public <T> T batch(Query<T> work) throws SQLException {
        if (scope.get()!=null) return work.read();
        ReadScope current = new ReadScope();
        scope.set(current);
        try {
            return work.read();
        } finally {
            scope.remove();
            if (current.db!=null) current.db.close();
        }
    }

    private Connection reader() throws SQLException {
        Connection connection = DatabaseConnection.getAssistantConnection();
        try {
            connection.setReadOnly(true);
            return connection;
        } catch (SQLException e) {
            connection.close();
            throw e;
        }
    }

    private Connection connection() throws SQLException {
        ReadScope current = scope.get();
        if (current.db==null) current.db=reader();
        return current.db;
    }

    public Catalog catalog() throws SQLException {
        return batch(this::readCatalog);
    }

    private Catalog readCatalog() throws SQLException {
        // Include scheduled titles first when a large catalog needs truncating.
        String sql = """
                SELECT m.*, COALESCE(p.recent,0) recent FROM movies m
                LEFT JOIN (SELECT s.movie_id, COUNT(*) recent FROM bookings b
                  JOIN shows s ON s.show_id=b.show_id
                  WHERE b.status='CONFIRMED' AND b.booking_date >= TIMESTAMPADD(DAY,-30,CURRENT_TIMESTAMP)
                  GROUP BY s.movie_id) p ON p.movie_id=m.movie_id
                WHERE TRIM(m.title)<>''
                ORDER BY EXISTS (SELECT 1 FROM shows s WHERE s.movie_id=m.movie_id
                  AND s.status='ACTIVE' AND s.show_date>=CURRENT_DATE) DESC,
                  recent DESC,m.tmdb_popularity DESC,m.movie_id LIMIT 1200
                """;
        try (PreparedStatement stmt = connection().prepareStatement(sql)) {
            stmt.setQueryTimeout(5);
            var movies = new ArrayList<Movie>();
            var recent = new java.util.HashMap<Integer,Integer>();
            var mapper = new MovieDAO();
            try (var rows = stmt.executeQuery()) {
                while (rows.next()) {
                    Movie movie = mapper.mapResultSetToMovie(rows);
                    movies.add(movie);
                    if (rows.getInt("recent") > 0) recent.put(movie.getMovieId(), rows.getInt("recent"));
                }
            }
            return new Catalog(movies, recent);
        }
    }

    public Profile profile(int userId) throws SQLException {
        return batch(() -> readProfile(userId));
    }

    private Profile readProfile(int userId) throws SQLException {
        String sql = """
                SELECT m.*, a.kind, a.occurred FROM (
                  (SELECT movie_id, 'FAVORITE' kind, created_at occurred FROM favorites
                   WHERE user_id=? ORDER BY created_at DESC,movie_id LIMIT 150)
                  UNION ALL
                  (SELECT movie_id, 'WATCHLIST', created_at FROM watchlist
                   WHERE user_id=? ORDER BY created_at DESC,movie_id LIMIT 150)
                  UNION ALL
                  (SELECT s.movie_id, CASE WHEN b.is_verified=TRUE AND b.verified_at IS NOT NULL THEN 'VERIFIED' ELSE 'BOOKED' END, b.booking_date
                   FROM bookings b JOIN shows s ON s.show_id=b.show_id
                   WHERE b.user_id=? AND b.status='CONFIRMED' ORDER BY b.booking_date DESC,b.booking_id LIMIT 100)
                  UNION ALL
                  (SELECT movie_id,'VIEW',viewed_at FROM recently_viewed
                   WHERE user_id=? AND viewed_at >= TIMESTAMPADD(DAY,-30,CURRENT_TIMESTAMP) ORDER BY viewed_at DESC,movie_id LIMIT 15)
                ) a JOIN movies m ON m.movie_id=a.movie_id ORDER BY a.occurred DESC,m.movie_id,a.kind
                """;
        Connection db=connection();
        try (PreparedStatement prefs = db.prepareStatement(
                     "SELECT preferred_genres,preferred_languages FROM user_preferences WHERE user_id=?");
             PreparedStatement stmt = db.prepareStatement(sql)) {
            String genres = null, languages = null;
            prefs.setQueryTimeout(5);
            prefs.setInt(1, userId);
            try (var rows = prefs.executeQuery()) {
                if (rows.next()) {
                    genres = rows.getString(1);
                    languages = rows.getString(2);
                }
            }
            stmt.setQueryTimeout(5);
            for (int i=1; i<=4; i++) stmt.setInt(i,userId);
            var events = new ArrayList<Signal>();
            var mapper = new MovieDAO();
            try (var rows = stmt.executeQuery()) {
                while (rows.next()) {
                    var date = rows.getDate("occurred");
                    events.add(new Signal(mapper.mapResultSetToMovie(rows), Kind.valueOf(rows.getString("kind")),
                            date == null ? null : date.toLocalDate()));
                }
            }
            return new Profile(genres, languages, events);
        }
    }

    /** Check each active show for at least one selectable seat. Never cache this as inventory. */
    private static final String BOOKABLE = """
            FROM shows s JOIN theatres t ON t.theatre_id=s.theatre_id
            JOIN movies m ON m.movie_id=s.movie_id
            WHERE s.status='ACTIVE' AND t.status='ACTIVE' AND s.ticket_price IS NOT NULL
              AND m.release_date<=CURRENT_DATE
              AND (s.show_date>CURRENT_DATE OR (s.show_date=CURRENT_DATE AND s.show_time>CURRENT_TIME))
              AND EXISTS (SELECT 1 FROM seats a WHERE a.theatre_id=s.theatre_id AND a.status<>'INACTIVE'
                AND NOT EXISTS (SELECT 1 FROM bookings b JOIN booking_details d ON d.booking_id=b.booking_id
                     WHERE b.show_id=s.show_id AND b.status='CONFIRMED' AND d.seat_id=a.seat_id)
                AND NOT EXISTS (SELECT 1 FROM seat_holds h WHERE h.show_id=s.show_id AND h.seat_id=a.seat_id
                     AND h.status='ACTIVE' AND h.expires_at>NOW()))
            """;

    public java.util.Set<Integer> available() throws SQLException {
        return batch(() -> {
            try (PreparedStatement stmt = connection().prepareStatement("SELECT DISTINCT s.movie_id " + BOOKABLE)) {
                stmt.setQueryTimeout(5);
                var ids = new java.util.HashSet<Integer>();
                try (var rows = stmt.executeQuery()) {
                    while (rows.next()) ids.add(rows.getInt(1));
                }
                return java.util.Set.copyOf(ids);
            }
        });
    }

    /** Recheck the exact shows when following a card, including changes since rendering. */
    public List<com.movieticket.model.Show> bookableShows(int movieId) throws SQLException {
        return batch(() -> {
            String sql = "SELECT s.* " + BOOKABLE + " AND s.movie_id=? ORDER BY s.show_date,s.show_time,s.show_id";
            try (PreparedStatement stmt=connection().prepareStatement(sql)) {
                stmt.setInt(1,movieId);
                stmt.setQueryTimeout(5);
                var shows = new ArrayList<com.movieticket.model.Show>();
                var mapper = new ShowDAO();
                try (var rows = stmt.executeQuery()) {
                    while (rows.next()) shows.add(mapper.mapResultSetToShow(rows));
                }
                return shows;
            }
        });
    }

    public List<String> getWatchedGenres(int userId) {
        String query = "SELECT m.genre, COUNT(*) as count " +
                       "FROM bookings b " +
                       "JOIN shows s ON b.show_id = s.show_id " +
                       "JOIN movies m ON s.movie_id = m.movie_id " +
                       "WHERE b.user_id = ? AND b.status = 'CONFIRMED' " +
                       "GROUP BY m.genre " +
                       "ORDER BY count DESC";
        List<String> genres = new ArrayList<>();
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
             
            stmt.setInt(1, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    genres.add(rs.getString("genre"));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return genres;
    }

    public List<String> getWatchedLanguages(int userId) {
        String query = "SELECT m.language, COUNT(*) as count " +
                       "FROM bookings b " +
                       "JOIN shows s ON b.show_id = s.show_id " +
                       "JOIN movies m ON s.movie_id = m.movie_id " +
                       "WHERE b.user_id = ? AND b.status = 'CONFIRMED' " +
                       "GROUP BY m.language " +
                       "ORDER BY count DESC";
        List<String> languages = new ArrayList<>();
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
             
            stmt.setInt(1, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    languages.add(rs.getString("language"));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return languages;
    }

    public List<Integer> getHighlyRatedMovieIds(int userId) {
        String query = "SELECT movie_id FROM reviews WHERE user_id = ? AND rating >= 4 AND status = 'VISIBLE'";
        List<Integer> movieIds = new ArrayList<>();
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query)) {
             
            stmt.setInt(1, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    movieIds.add(rs.getInt("movie_id"));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return movieIds;
    }

    public List<String> getTopPreferredGenres() {
        String query = "SELECT preferred_genres FROM user_preferences";
        List<String> allGenres = new ArrayList<>();
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                String genresStr = rs.getString("preferred_genres");
                if (genresStr != null && !genresStr.isEmpty()) {
                    String[] parts = genresStr.split(",");
                    for (String p : parts) {
                        allGenres.add(p.trim());
                    }
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        for (String g : allGenres) {
            counts.put(g, counts.getOrDefault(g, 0) + 1);
        }
        
        List<java.util.Map.Entry<String, Integer>> list = new ArrayList<>(counts.entrySet());
        list.sort((a, b) -> b.getValue().compareTo(a.getValue()));
        
        List<String> sortedGenres = new ArrayList<>();
        for (int i = 0; i < Math.min(5, list.size()); i++) {
            sortedGenres.add(list.get(i).getKey() + " (" + list.get(i).getValue() + ")");
        }
        return sortedGenres;
    }
}
