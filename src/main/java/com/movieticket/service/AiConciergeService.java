package com.movieticket.service;

import com.movieticket.dao.MovieDAO;
import com.movieticket.model.Movie;
import com.movieticket.model.MovieSearchCriteria;

import java.util.List;

public class AiConciergeService {

    private final KieMovieAssistantService assistantService;
    private final MovieDAO movieDAO;
    private MovieSearchCriteria currentCriteria;

    public AiConciergeService() {
        this.assistantService = new KieMovieAssistantService();
        this.movieDAO = new MovieDAO();
    }

    public void clearHistory() {
        this.currentCriteria = null;
        this.assistantService.clearHistory();
    }

    public List<Movie> getRecommendations(String userPrompt) {
        String prevJson = null;
        if (currentCriteria != null) {
            prevJson = buildJsonFromCriteria(currentCriteria);
        }

        MovieSearchCriteria criteria = assistantService.parseSearchCriteria(userPrompt, prevJson);
        if (criteria == null) {
            return null; // AI failure
        }

        // Update context for next conversational turn
        this.currentCriteria = criteria;

        // If similarity keyword is set, find that movie and inherit its genre
        if (criteria.getSimilarityKeyword() != null && !criteria.getSimilarityKeyword().isEmpty()) {
            List<Movie> simMatches = movieDAO.searchMovies(criteria.getSimilarityKeyword());
            if (!simMatches.isEmpty() && simMatches.get(0).getGenre() != null) {
                criteria.setGenre(simMatches.get(0).getGenre());
            }
        }

        return movieDAO.smartSearch(criteria);
    }

    private String buildJsonFromCriteria(MovieSearchCriteria criteria) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        if (criteria.getGenre() != null) { 
            sb.append("\"genre\":\"").append(criteria.getGenre()).append("\""); 
            first = false; 
        }
        if (criteria.getLanguage() != null) { 
            if(!first) sb.append(","); 
            sb.append("\"language\":\"").append(criteria.getLanguage()).append("\""); 
            first = false; 
        }
        if (criteria.getMinRating() != null) { 
            if(!first) sb.append(","); 
            sb.append("\"minRating\":").append(criteria.getMinRating()); 
            first = false; 
        }
        if (criteria.getMaxRating() != null) { 
            if(!first) sb.append(","); 
            sb.append("\"maxRating\":").append(criteria.getMaxRating()); 
            first = false; 
        }
        if (criteria.getMinYear() != null) { 
            if(!first) sb.append(","); 
            sb.append("\"minYear\":").append(criteria.getMinYear()); 
            first = false; 
        }
        if (criteria.getMaxYear() != null) { 
            if(!first) sb.append(","); 
            sb.append("\"maxYear\":").append(criteria.getMaxYear()); 
            first = false; 
        }
        if (criteria.getMinDuration() != null) { 
            if(!first) sb.append(","); 
            sb.append("\"minDuration\":").append(criteria.getMinDuration()); 
            first = false; 
        }
        if (criteria.getMaxDuration() != null) { 
            if(!first) sb.append(","); 
            sb.append("\"maxDuration\":").append(criteria.getMaxDuration()); 
            first = false; 
        }
        if (criteria.getKeyword() != null) {
            if(!first) sb.append(",");
            sb.append("\"keyword\":\"").append(criteria.getKeyword()).append("\"");
        }
        sb.append("}");
        return sb.toString();
    }
}
