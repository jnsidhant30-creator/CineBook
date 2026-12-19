package com.movieticket;

import com.movieticket.dao.MovieDAO;
import com.movieticket.dao.ShowDAO;
import com.movieticket.dao.TheatreDAO;
import com.movieticket.model.Movie;
import com.movieticket.model.TmdbMovie;
import com.movieticket.util.DatabaseConnection;
import com.movieticket.util.DatabaseSeeder;
import com.movieticket.util.TmdbMovieService;
import com.movieticket.view.components.MovieCardPanel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class RuntimeDeploymentVerification {

    private final MovieDAO movieDAO = new MovieDAO();
    private final ShowDAO showDAO = new ShowDAO();
    private final TheatreDAO theatreDAO = new TheatreDAO();
    private final TmdbMovieService tmdbService = new TmdbMovieService();
    private final ZoneId kolkataZone = ZoneId.of("Asia/Kolkata");

    @Test
    @DisplayName("1. Verify Database Section Queries & Population")
    void testFiveSectionsPopulation() {
        System.out.println("=== 1. VERIFYING 5 SECTIONS POPULATION ===");

        List<Movie> nowShowing = movieDAO.getNowShowingMovies(20);
        List<Movie> latest = movieDAO.getLatestMovies(20);
        List<Movie> upcoming = movieDAO.getUpcomingMovies(20);
        List<Movie> indian = movieDAO.getBollywoodAndIndianMovies(20);
        List<Movie> popular = movieDAO.getPopularMovies(20);

        System.out.println("Now Showing Movies count: " + nowShowing.size());
        System.out.println("Latest Releases count: " + latest.size());
        System.out.println("Upcoming Movies count: " + upcoming.size());
        System.out.println("Bollywood & Indian Cinema count: " + indian.size());
        System.out.println("Popular Movies count: " + popular.size());

        assertFalse(nowShowing.isEmpty(), "Now Showing section must not be empty");
        assertFalse(latest.isEmpty(), "Latest Releases section must not be empty");
        assertFalse(upcoming.isEmpty(), "Upcoming Movies section must not be empty");
        assertFalse(indian.isEmpty(), "Bollywood & Indian Cinema section must not be empty");
        assertFalse(popular.isEmpty(), "Popular Movies section must not be empty");
    }

    @Test
    @DisplayName("2. Verify Jailer 2 TMDB Metadata & Indian Release Date")
    void testJailer2MetadataAndReleaseDate() {
        System.out.println("=== 2. VERIFYING JAILER 2 TMDB METADATA ===");

        // Search in TMDB
        List<TmdbMovie> searchResults = tmdbService.searchMovies("Jailer 2");
        assertNotNull(searchResults, "Jailer 2 TMDB search should return results");
        assertFalse(searchResults.isEmpty(), "Jailer 2 should be found on TMDB");

        TmdbMovie jailer2Tmdb = searchResults.stream()
                .filter(m -> m.getTitle() != null && m.getTitle().toLowerCase().contains("jailer 2"))
                .findFirst()
                .orElse(searchResults.get(0));

        System.out.println("Found TMDB Title: " + jailer2Tmdb.getTitle());
        System.out.println("TMDB ID: " + jailer2Tmdb.getTmdbId());
        System.out.println("TMDB Poster Path: " + jailer2Tmdb.getPosterPath());
        System.out.println("TMDB Release Date: " + jailer2Tmdb.getReleaseDate());
        System.out.println("TMDB Vote Average: " + jailer2Tmdb.getVoteAverage());

        assertEquals(1234139, jailer2Tmdb.getTmdbId(), "Jailer 2 should match verified TMDB ID");
        assertNotNull(jailer2Tmdb.getPosterPath(), "Poster path should not be null");

        // Verify in MySQL
        Optional<Movie> jailer2Db = movieDAO.findByTmdbId(1234139);
        assertTrue(jailer2Db.isPresent(), "Jailer 2 must exist in MySQL database");

        Movie dbMovie = jailer2Db.get();
        System.out.println("Database Title: " + dbMovie.getTitle());
        System.out.println("Database Release Date: " + dbMovie.getReleaseDate());
        System.out.println("Database Poster URL / Path: " + dbMovie.getPosterUrl());

        // Check shows count in MySQL
        int showCount = 0;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM shows WHERE movie_id = ?")) {
            ps.setInt(1, dbMovie.getMovieId());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) showCount = rs.getInt(1);
            }
        } catch (Exception e) {
            fail("Failed to query shows for Jailer 2: " + e.getMessage());
        }

        System.out.println("Active Shows for Jailer 2: " + showCount);
        assertEquals(0, showCount, "Jailer 2 must have 0 fake showtimes in production database");
    }

    @Test
    @DisplayName("3. Verify Release Status Calculation & Card Action Logic")
    void testReleaseStatusAndCardActionLogic() {
        System.out.println("=== 3. VERIFYING RELEASE STATUS & CARD ACTIONS ===");

        LocalDate today = LocalDate.now(kolkataZone);
        System.out.println("Current Date in Asia/Kolkata: " + today);

        Set<Integer> movieIdsWithShows = movieDAO.getMovieIdsWithShows();
        System.out.println("Total Movies with active showtimes: " + movieIdsWithShows.size());

        // Test Case A: Movie with active shows -> BOOK TICKETS
        Optional<Movie> movieWithShows = movieDAO.getAllMovies().stream()
                .filter(m -> movieIdsWithShows.contains(m.getMovieId()))
                .findFirst();

        assertTrue(movieWithShows.isPresent(), "There should be at least one movie with active shows");
        MovieCardPanel cardActive = new MovieCardPanel(movieWithShows.get(), true);
        JButton btnActive = cardActive.getBookButton();
        System.out.println("Movie with Shows ('" + movieWithShows.get().getTitle() + "') Button Text: " + btnActive.getText());
        assertTrue(btnActive.getText().toUpperCase().contains("BOOK"), "Button must offer BOOK TICKETS for movie with shows");

        // Test Case B: Released movie with NO shows -> VIEW DETAILS
        Optional<Movie> releasedNoShows = movieDAO.getAllMovies().stream()
                .filter(m -> !movieIdsWithShows.contains(m.getMovieId()) && !m.isUpcoming())
                .findFirst();

        assertTrue(releasedNoShows.isPresent(), "There should be at least one released movie without shows");
        MovieCardPanel cardNoShows = new MovieCardPanel(releasedNoShows.get(), false);
        JButton btnNoShows = cardNoShows.getBookButton();
        System.out.println("Released Movie without Shows ('" + releasedNoShows.get().getTitle() + "') Button Text: " + btnNoShows.getText());
        assertTrue(btnNoShows.getText().toUpperCase().contains("VIEW DETAILS"), "Button must display VIEW DETAILS for released movie without shows");

        // Test Case C: Upcoming movie -> COMING SOON
        Optional<Movie> upcomingMovie = movieDAO.getAllMovies().stream()
                .filter(Movie::isUpcoming)
                .findFirst();

        if (upcomingMovie.isPresent()) {
            MovieCardPanel cardUpcoming = new MovieCardPanel(upcomingMovie.get(), false);
            JButton btnUpcoming = cardUpcoming.getBookButton();
            System.out.println("Upcoming Movie ('" + upcomingMovie.get().getTitle() + "') Button Text: " + btnUpcoming.getText());
            assertTrue(btnUpcoming.getText().toUpperCase().contains("COMING SOON"), "Button must display COMING SOON for upcoming movies");
        }
    }

    @Test
    @DisplayName("4. Verify Refresh Latest Movies & No Duplicates")
    void testRefreshLatestMoviesAndDuplicatePrevention() {
        System.out.println("=== 4. VERIFYING REFRESH & DUPLICATE PREVENTION ===");

        // Check duplicates before sync
        int duplicatesBefore = checkTmdbDuplicates();
        System.out.println("Duplicate TMDB IDs before sync: " + duplicatesBefore);
        assertEquals(0, duplicatesBefore, "There must be 0 duplicate TMDB records before sync");

        // Execute live sync
        DatabaseSeeder.syncLiveMoviesFromTmdb(
                msg -> System.out.println("[LiveSync] " + msg),
                () -> System.out.println("[LiveSync] Completed callback.")
        );

        // Check duplicates after sync
        int duplicatesAfter = checkTmdbDuplicates();
        System.out.println("Duplicate TMDB IDs after sync: " + duplicatesAfter);
        assertEquals(0, duplicatesAfter, "There must be 0 duplicate TMDB records after sync");
    }

    @Test
    @DisplayName("5. Verify Existing Records Integrity")
    void testDatabaseIntegrity() {
        System.out.println("=== 5. VERIFYING DATABASE INTEGRITY ===");

        try (Connection conn = DatabaseConnection.getConnection()) {
            int movieCount = getCount(conn, "SELECT COUNT(*) FROM movies");
            int theatreCount = getCount(conn, "SELECT COUNT(*) FROM theatres");
            int screenCount = getCount(conn, "SELECT COUNT(*) FROM screens");
            int showCount = getCount(conn, "SELECT COUNT(*) FROM shows");
            int bookingCount = getCount(conn, "SELECT COUNT(*) FROM bookings");
            int userCount = getCount(conn, "SELECT COUNT(*) FROM users");

            System.out.println("Total Movies: " + movieCount);
            System.out.println("Total Theatres: " + theatreCount);
            System.out.println("Total Screens: " + screenCount);
            System.out.println("Total Shows: " + showCount);
            System.out.println("Total Bookings: " + bookingCount);
            System.out.println("Total Users: " + userCount);

            assertTrue(movieCount >= 46, "All 46 legacy movies plus new discoveries must be present");
            assertEquals(5, theatreCount, "Theatres count must be preserved exactly at 5");
            assertEquals(12, screenCount, "Screens count must be preserved exactly at 12");
            assertEquals(122, showCount, "Shows count must be preserved exactly at 122");
            assertEquals(12, bookingCount, "Bookings count must be preserved exactly at 12");
            assertTrue(userCount >= 1, "Users table must be preserved");
        } catch (Exception e) {
            fail("Database integrity check failed: " + e.getMessage());
        }
    }

    @Test
    @DisplayName("6. Verify Search and Regional Filters")
    void testSearchAndFilters() {
        System.out.println("=== 6. VERIFYING SEARCH AND FILTERS ===");

        // Search by keyword "Jailer"
        List<Movie> jailerResults = movieDAO.filterMovies("Jailer", "All Genres", "All Languages");
        System.out.println("Search 'Jailer' matches: " + jailerResults.size());
        assertFalse(jailerResults.isEmpty(), "Search for 'Jailer' should return records");

        // Filter by Tamil
        List<Movie> tamilMovies = movieDAO.filterMovies(null, "All Genres", "Tamil");
        System.out.println("Filtered Tamil movies count: " + tamilMovies.size());
        assertFalse(tamilMovies.isEmpty(), "Tamil regional movies should be discoverable");

        // Filter by Telugu
        List<Movie> teluguMovies = movieDAO.filterMovies(null, "All Genres", "Telugu");
        System.out.println("Filtered Telugu movies count: " + teluguMovies.size());
        assertFalse(teluguMovies.isEmpty(), "Telugu regional movies should be discoverable");

        // Filter by Hindi
        List<Movie> hindiMovies = movieDAO.filterMovies(null, "All Genres", "Hindi");
        System.out.println("Filtered Hindi movies count: " + hindiMovies.size());
        assertFalse(hindiMovies.isEmpty(), "Hindi/Bollywood movies should be discoverable");
    }

    private int checkTmdbDuplicates() {
        String sql = "SELECT COUNT(*) FROM (" +
                "  SELECT tmdb_id FROM movies " +
                "  WHERE tmdb_id IS NOT NULL AND tmdb_id > 0 " +
                "  GROUP BY tmdb_id HAVING COUNT(*) > 1" +
                ") AS dups";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) return rs.getInt(1);
        } catch (Exception e) {
            System.err.println("Error checking duplicates: " + e.getMessage());
        }
        return 0;
    }

    private int getCount(Connection conn, String sql) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) return rs.getInt(1);
        }
        return 0;
    }
}
