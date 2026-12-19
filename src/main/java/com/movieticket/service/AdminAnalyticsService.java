package com.movieticket.service;

import com.movieticket.dao.AdminAnalyticsDAO;
import com.movieticket.dao.RecommendationDAO;
import com.movieticket.util.UserSession;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Service layer for Admin Analytics.
 * Validates admin role before fetching data.
 */
public class AdminAnalyticsService {

    private final AdminAnalyticsDAO analyticsDAO;
    private final RecommendationDAO recommendationDAO;

    public AdminAnalyticsService() {
        this.analyticsDAO = new AdminAnalyticsDAO();
        this.recommendationDAO = new RecommendationDAO();
    }

    private void checkAdminAccess() {
        UserSession session = UserSession.getInstance();
        if (session == null || session.getRole() == null || !session.getRole().equalsIgnoreCase("ADMIN")) {
            throw new SecurityException("Access denied: Administrator privileges required.");
        }
    }

    public BigDecimal getTotalRevenue() { checkAdminAccess(); return analyticsDAO.getTotalRevenue(); }
    public BigDecimal getRevenueToday() { checkAdminAccess(); return analyticsDAO.getRevenueToday(); }
    public BigDecimal getRevenueThisMonth() { checkAdminAccess(); return analyticsDAO.getRevenueThisMonth(); }
    public int getTotalConfirmedBookings() { checkAdminAccess(); return analyticsDAO.getTotalConfirmedBookings(); }
    public int getBookingsToday() { checkAdminAccess(); return analyticsDAO.getBookingsToday(); }
    public int getTotalTicketsSold() { checkAdminAccess(); return analyticsDAO.getTotalTicketsSold(); }

    public Map<String, BigDecimal> getDailyRevenue(int lastDays) { checkAdminAccess(); return analyticsDAO.getDailyRevenue(lastDays); }
    public Map<String, Integer> getDailyBookingCounts(int lastDays) { checkAdminAccess(); return analyticsDAO.getDailyBookingCounts(lastDays); }
    public Map<String, Integer> getTopMoviesByTickets(int topN) { checkAdminAccess(); return analyticsDAO.getTopMoviesByTickets(topN); }
    public Map<String, BigDecimal> getTheatreRevenue() { checkAdminAccess(); return analyticsDAO.getTheatreRevenue(); }
    public Map<String, Double> getTheatreOccupancy() { checkAdminAccess(); return analyticsDAO.getTheatreOccupancy(); }
    public Map<String, Integer> getBookingsBySeatType() { checkAdminAccess(); return analyticsDAO.getBookingsBySeatType(); }
    public Map<String, Double> getTopRatedMovies(int topN) { checkAdminAccess(); return analyticsDAO.getTopRatedMovies(topN); }
    public List<String> getTopPreferredGenres() { checkAdminAccess(); return recommendationDAO.getTopPreferredGenres(); }
    
    public Map<String, AdminAnalyticsDAO.MovieDemand> getMovieDemand(int lastDays) { checkAdminAccess(); return analyticsDAO.getMovieDemand(lastDays); }
    public Map<String, AdminAnalyticsDAO.TheatreDemand> getTheatreDemand(int lastDays) { checkAdminAccess(); return analyticsDAO.getTheatreDemand(lastDays); }
    public Map<String, BigDecimal> getRevenueSummary(int lastDays) { checkAdminAccess(); return analyticsDAO.getRevenueSummary(lastDays); }
}
