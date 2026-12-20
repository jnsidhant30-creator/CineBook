package com.movieticket.service;

import com.movieticket.model.*;
import com.movieticket.model.RecommendationData.*;
import com.movieticket.util.*;
import java.sql.SQLException;
import java.time.*;
import java.util.*;

/** Compatibility adapter for callers with an existing local catalog. */
public class PersonalizedRecommendationService {
    public List<Movie> getPersonalizedRecommendations(int userId, List<Movie> activeMovies) {
        if (activeMovies==null || activeMovies.isEmpty()) return List.of();
        var user=UserSession.getInstance().getCurrentUser();
        if (user!=null && userId==user.getUserId()) {
            try {
                return RecommendationService.SHARED.filtered(user,activeMovies,Category.FOR_YOU,null,true)
                        .stream().map(RecommendedMovie::getMovie).toList();
            } catch (SQLException unavailable) { /* public catalog only */ }
        }
        return new RecommendationScoringService(RecommendationScoringService.Weights.configured())
                .rank(new Catalog(activeMovies,Map.of()),Profile.EMPTY,Set.of(),Category.FOR_YOU,null,
                        LocalDate.now(ZoneId.of("Asia/Kolkata")),true,activeMovies.size())
                .stream().map(RecommendedMovie::getMovie).toList();
    }
}
