package com.movieticket;

import com.movieticket.dao.MovieDAO;
import com.movieticket.dao.ShowDAO;
import com.movieticket.model.Movie;
import com.movieticket.model.Show;
import com.movieticket.model.TmdbMovie;
import com.movieticket.util.DatabaseSeeder;
import com.movieticket.util.TmdbConfig;
import com.movieticket.util.TmdbMovieService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.TestMethodOrder;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@org.junit.jupiter.api.Tag("liveCatalog")
public class MovieDiscoveryAndSectionsTest {

    private static MovieDAO movieDAO;
    private static ShowDAO showDAO;
    private static TmdbMovieService tmdbService;

    @BeforeAll
    public static void setUp() {
        movieDAO = new MovieDAO();
        showDAO = new ShowDAO();
        tmdbService = new TmdbMovieService();
    }

    @Test
    @Order(1)
    public void testTmdbConfigAndEndpoints() {
        assertTrue(TmdbConfig.isConfigured(), "TMDB API Key must be configured");
        assertEquals("https://api.tmdb.org/3", TmdbConfig.getInstance().getBaseUrl(), "Base URL should be CloudFront CDN alias https://api.tmdb.org/3 to prevent Indian ISP DNS poisoning");
    }

    @Test
    @Order(2)
    public void testDiscoverNowPlayingAndUpcomingInIndia() {
        List<TmdbMovie> nowPlaying = tmdbService.getNowPlayingMovies("IN", 1);
        assertNotNull(nowPlaying, "Now Playing in India list should not be null");
        assertFalse(nowPlaying.isEmpty(), "Now Playing in India should return movies");

        List<TmdbMovie> upcoming = tmdbService.getUpcomingMovies("IN", 1);
        assertNotNull(upcoming, "Upcoming in India list should not be null");
        assertFalse(upcoming.isEmpty(), "Upcoming in India should return movies");
    }

    @Test
    @Order(3)
    public void testDiscoverBollywoodAndRegionalCinema() {
        // Bollywood (Hindi)
        List<TmdbMovie> hindiMovies = tmdbService.discoverIndianMovies("hi", "primary_release_date.desc", 1);
        assertNotNull(hindiMovies, "Hindi movies should not be null");
        assertFalse(hindiMovies.isEmpty(), "Hindi discovery should return movies");

        // Regional (Tamil, Telugu, Malayalam, Kannada)
        List<TmdbMovie> regionalMovies = tmdbService.discoverIndianMovies("ta|te|ml|kn", "primary_release_date.desc", 1);
        assertNotNull(regionalMovies, "Regional movies should not be null");
        assertFalse(regionalMovies.isEmpty(), "Regional discovery should return movies");
    }

    @Test
    @Order(4)
    public void testJailer2Discovery() {
        List<TmdbMovie> results = tmdbService.searchMovies("Jailer 2");
        assertNotNull(results, "Search results for Jailer 2 should not be null");
        assertFalse(results.isEmpty(), "TMDB should return at least one match for Jailer 2");

        TmdbMovie jailer2 = null;
        for (TmdbMovie m : results) {
            if (m.getTitle() != null && m.getTitle().equalsIgnoreCase("Jailer 2")) {
                jailer2 = m;
                break;
            }
        }

        assertNotNull(jailer2, "Jailer 2 must be found in TMDB");
        assertEquals("Jailer 2", jailer2.getTitle());
        assertTrue(jailer2.getTmdbId() > 0, "Jailer 2 must have a valid TMDB ID");
        assertNotNull(jailer2.getPosterPath(), "Jailer 2 should have a valid poster path in TMDB");
    }

    @Test
    @Order(5)
    public void testLiveSyncPreservesExistingAndUpsertsWithoutFakeShows() {
        int initialMovieCount = movieDAO.getAllMovies().size();
        assertTrue(initialMovieCount >= 46, "Initial movie count should be at least 46");

        int initialShowCount = showDAO.getAllShows().size();

        // Run live sync
        DatabaseSeeder.syncLiveMoviesFromTmdb(status -> System.out.println("[TestSync] " + status), null);

        int postMovieCount = movieDAO.getAllMovies().size();
        assertTrue(postMovieCount >= initialMovieCount, "Movie count after sync must be >= initial count (no deletions)");

        int postShowCount = showDAO.getAllShows().size();
        assertEquals(initialShowCount, postShowCount, "Live synchronization must NOT create fake shows or bookings");

        // Verify Jailer 2 is present in the database
        Optional<Movie> jailer2Opt = movieDAO.getAllMovies().stream()
                .filter(m -> m.getTitle() != null && m.getTitle().equalsIgnoreCase("Jailer 2"))
                .findFirst();
        assertTrue(jailer2Opt.isPresent(), "Jailer 2 should be present in CineBook MySQL database after sync");

        Movie j2 = jailer2Opt.get();
        assertNotNull(j2.getStatusCalculated(), "Jailer 2 must have a valid calculated status");
        assertNotNull(j2.getReleaseDate(), "Jailer 2 must have its confirmed TMDB release date");

        // Verify it has no shows
        List<Show> j2Shows = showDAO.getShowsByMovie(j2.getMovieId());
        assertTrue(j2Shows.isEmpty(), "Jailer 2 should have NO shows in the database");

        // Verify no duplicate TMDB IDs in database
        List<Movie> all = movieDAO.getAllMovies();
        java.util.Set<Integer> seenTmdbIds = new java.util.HashSet<>();
        for (Movie m : all) {
            if (m.getTmdbId() != null && m.getTmdbId() > 0) {
                assertFalse(seenTmdbIds.contains(m.getTmdbId()),
                        "Duplicate TMDB ID found in database: " + m.getTmdbId() + " (" + m.getTitle() + ")");
                seenTmdbIds.add(m.getTmdbId());
            }
        }
    }

    @Test
    @Order(6)
    public void testFiveMovieSections() {
        List<Movie> nowShowing = movieDAO.getNowShowingMovies(10);
        assertNotNull(nowShowing);
        assertFalse(nowShowing.isEmpty(), "Now Showing section should not be empty");

        List<Movie> latest = movieDAO.getLatestMovies(10);
        assertNotNull(latest);
        assertFalse(latest.isEmpty(), "Latest section should not be empty");

        List<Movie> upcoming = movieDAO.getUpcomingMovies(10);
        assertNotNull(upcoming);
        assertFalse(upcoming.isEmpty(), "Upcoming section should not be empty");

        List<Movie> indian = movieDAO.getBollywoodAndIndianMovies(10);
        assertNotNull(indian);
        assertFalse(indian.isEmpty(), "Bollywood & Indian cinema section should not be empty");

        List<Movie> popular = movieDAO.getPopularMovies(10);
        assertNotNull(popular);
        assertFalse(popular.isEmpty(), "Popular section should not be empty");

        Set<Integer> showIds = movieDAO.getMovieIdsWithShows();
        assertNotNull(showIds);
        assertFalse(showIds.isEmpty(), "There should be movies with existing shows");
    }

    @Test
    @Order(7)
    public void testLanguageAndGenreFiltering() {
        List<Movie> hindiResults = movieDAO.filterMovies(null, "All Genres", "Hindi");
        assertNotNull(hindiResults);
        assertFalse(hindiResults.isEmpty(), "Filtering by Hindi should return movies");

        List<Movie> actionResults = movieDAO.filterMovies(null, "Action", "All Languages");
        assertNotNull(actionResults);
        assertFalse(actionResults.isEmpty(), "Filtering by Action genre should return movies");

        List<Movie> searchJailer = movieDAO.filterMovies("Jailer", "All Genres", "All Languages");
        assertNotNull(searchJailer);
        assertFalse(searchJailer.isEmpty(), "Searching for 'Jailer' should return Jailer movies");
    }
}
