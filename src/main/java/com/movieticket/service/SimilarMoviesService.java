package com.movieticket.service;

import com.movieticket.model.*;
import com.movieticket.model.RecommendationData.*;
import java.time.*;
import java.util.*;

/** Compatibility adapter for callers with an existing local catalog. */
public class SimilarMoviesService {
    public List<Movie> getSimilarMovies(Movie movie, List<Movie> candidates) {
        if (movie==null || candidates==null) return List.of();
        return new RecommendationScoringService(RecommendationScoringService.Weights.configured())
                .rank(new Catalog(candidates,Map.of()),Profile.EMPTY,Set.of(),Category.SIMILAR,movie,
                        LocalDate.now(ZoneId.of("Asia/Kolkata")),false,6)
                .stream().map(RecommendedMovie::getMovie).toList();
    }
}
