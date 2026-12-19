package com.movieticket.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class KieMovieAssistantServiceTest {

    @Test
    public void testAssistantInitialization() {
        // Just verify that the service can be instantiated without throwing errors
        // Note: Full testing of the AI endpoint requires a valid API key, which might not be present in CI
        assertDoesNotThrow(() -> {
            KieMovieAssistantService service = new KieMovieAssistantService();
            assertNotNull(service);
        });
    }

    @Test
    public void testClearHistory() {
        assertDoesNotThrow(() -> {
            KieMovieAssistantService service = new KieMovieAssistantService();
            service.clearHistory();
        });
    }

    @Test
    public void testBuildCriteriaFromJson() {
        KieMovieAssistantService service = new KieMovieAssistantService();
        String json = "{\"genre\":\"Action\", \"minRating\": 7.5, \"maxDuration\": 120, \"keyword\": \"avatar\"}";
        com.movieticket.model.MovieSearchCriteria criteria = service.buildCriteriaFromJson(json);
        
        assertNotNull(criteria);
        assertEquals("Action", criteria.getGenre());
        assertEquals("avatar", criteria.getKeyword());
        assertEquals(new java.math.BigDecimal("7.5"), criteria.getMinRating());
        assertEquals(120, criteria.getMaxDuration());
        assertNull(criteria.getLanguage());
    }

    @Test
    public void testCriteriaToJson() {
        KieMovieAssistantService service = new KieMovieAssistantService();
        com.movieticket.model.MovieSearchCriteria criteria = new com.movieticket.model.MovieSearchCriteria();
        criteria.setLanguage("English");
        criteria.setMinYear(2010);
        
        String json = service.criteriaToJson(criteria);
        assertTrue(json.contains("\"language\":\"English\""));
        assertTrue(json.contains("\"minYear\":2010"));
    }
}
