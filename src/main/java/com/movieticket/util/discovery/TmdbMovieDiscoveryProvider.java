package com.movieticket.util.discovery;

import com.movieticket.model.TmdbMovie;
import com.movieticket.model.UpcomingMovie;
import com.movieticket.util.TmdbConfig;
import com.movieticket.util.TmdbMovieService;

import java.sql.Date;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Live TMDB implementation of MovieDiscoveryProvider.
 * Fetches real upcoming Indian theatrical releases from the official TMDB API.
 */
public class TmdbMovieDiscoveryProvider implements MovieDiscoveryProvider {

    private final TmdbMovieService tmdbService;

    public TmdbMovieDiscoveryProvider() {
        this.tmdbService = new TmdbMovieService();
    }

    public TmdbMovieDiscoveryProvider(TmdbMovieService tmdbService) {
        this.tmdbService = tmdbService;
    }

    @Override
    public List<UpcomingMovie> discoverUpcomingMovies(LocalDate fromDate, LocalDate toDate) {
        List<UpcomingMovie> results = new ArrayList<>();
        if (!TmdbConfig.isConfigured()) {
            return results;
        }

        try {
            // Fetch multiple pages of upcoming Indian theatrical releases
            List<TmdbMovie> candidates = new ArrayList<>();
            for (int page = 1; page <= 3; page++) {
                List<TmdbMovie> pageMovies = tmdbService.getUpcomingMovies("IN", page);
                if (pageMovies != null && !pageMovies.isEmpty()) {
                    candidates.addAll(pageMovies);
                } else {
                    break;
                }
            }

            // Also fetch upcoming Bollywood / regional releases
            for (int page = 1; page <= 2; page++) {
                List<TmdbMovie> regional = tmdbService.discoverIndianMovies("hi|ta|te|ml|kn", "popularity.desc", page);
                if (regional != null && !regional.isEmpty()) {
                    candidates.addAll(regional);
                }
            }

            java.util.Set<Integer> seenTmdbIds = new java.util.HashSet<>();

            for (TmdbMovie tmdb : candidates) {
                if (tmdb == null || tmdb.getTmdbId() <= 0 || seenTmdbIds.contains(tmdb.getTmdbId())) {
                    continue;
                }
                seenTmdbIds.add(tmdb.getTmdbId());

                String relDateStr = tmdbService.getIndianTheatricalReleaseDate(tmdb.getTmdbId(), tmdb.getReleaseDate());
                LocalDate relDate = null;
                if (relDateStr != null && relDateStr.length() >= 10) {
                    try {
                        relDate = LocalDate.parse(relDateStr.substring(0, 10), DateTimeFormatter.ISO_LOCAL_DATE);
                    } catch (Exception ignored) {}
                }

                if (relDate != null) {
                    if (fromDate != null && relDate.isBefore(fromDate)) continue;
                    if (toDate != null && relDate.isAfter(toDate)) continue;
                }

                UpcomingMovie upcoming = new UpcomingMovie();
                upcoming.setTitle(tmdb.getTitle() != null ? tmdb.getTitle() : "Untitled");
                upcoming.setReleaseDate(relDate != null ? Date.valueOf(relDate) : null);
                upcoming.setImdbId(tmdb.getImdbId());
                if (tmdb.getPosterPath() != null && !tmdb.getPosterPath().isBlank()) {
                    upcoming.setPosterUrl(TmdbConfig.getInstance().buildImageUrl(tmdb.getPosterPath(), "w342"));
                }
                upcoming.setGenre(tmdb.getPrimaryGenre());
                upcoming.setDescription(tmdb.getOverview());
                upcoming.setStatus("NEW");
                upcoming.setSource("TMDB");

                results.add(upcoming);
            }
        } catch (Exception e) {
            System.err.println("[TmdbMovieDiscoveryProvider] Error discovering upcoming movies: " + e.getMessage());
        }

        return results;
    }
}
