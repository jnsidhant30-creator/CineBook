package com.movieticket.dao;

import com.movieticket.util.DatabaseConnection;
import java.math.BigDecimal;
import java.sql.*;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AdminAnalyticsDAO — Provides aggregated analytics data for the Admin Dashboard.
 */
public class AdminAnalyticsDAO {

    // ─── Summary KPIs ────────────────────────────────────────────────────────

    public BigDecimal getTotalRevenue() {
        return fetchDecimal("SELECT COALESCE(SUM(total_amount), 0) FROM bookings WHERE status = 'CONFIRMED'");
    }

    public BigDecimal getRevenueToday() {
        return fetchDecimal("SELECT COALESCE(SUM(total_amount), 0) FROM bookings WHERE status = 'CONFIRMED' AND DATE(booking_date) = CURDATE()");
    }

    public BigDecimal getRevenueThisMonth() {
        return fetchDecimal("SELECT COALESCE(SUM(total_amount), 0) FROM bookings WHERE status = 'CONFIRMED' AND MONTH(booking_date) = MONTH(CURDATE()) AND YEAR(booking_date) = YEAR(CURDATE())");
    }

    public int getTotalConfirmedBookings() {
        return fetchInt("SELECT COUNT(*) FROM bookings WHERE status = 'CONFIRMED'");
    }

    public int getBookingsToday() {
        return fetchInt("SELECT COUNT(*) FROM bookings WHERE DATE(booking_date) = CURDATE()");
    }

    public int getTotalTicketsSold() {
        String sql = "SELECT COUNT(*) FROM booking_details bd JOIN bookings b ON bd.booking_id = b.booking_id WHERE b.status = 'CONFIRMED'";
        return fetchInt(sql);
    }
    
    // ─── Movie Demand Analytics ──────────────────────────────────────────────
    
    public static class MovieDemand {
        public String movieTitle;
        public int bookings;
        public int tickets;
        public double occupancy;
        public BigDecimal revenue;
        public int cancellations;
    }
    
    public Map<String, MovieDemand> getMovieDemand(int lastDays) {
        Map<String, MovieDemand> result = new LinkedHashMap<>();
        String sql = "SELECT m.title, " +
                     "  COUNT(DISTINCT b.booking_id) as total_bookings, " +
                     "  COUNT(bd.id) as total_tickets, " +
                     "  SUM(b.total_amount) as total_revenue, " +
                     "  (SELECT COUNT(*) FROM bookings b2 JOIN shows s2 ON b2.show_id = s2.show_id WHERE s2.movie_id = m.movie_id AND b2.status = 'CANCELLED' AND b2.booking_date >= DATE_SUB(CURDATE(), INTERVAL ? DAY)) as cancellations, " +
                     "  (SELECT SUM(t.total_seats) FROM shows s3 JOIN theatres t ON s3.theatre_id = t.theatre_id WHERE s3.movie_id = m.movie_id AND s3.show_date >= DATE_SUB(CURDATE(), INTERVAL ? DAY)) as total_seats " +
                     "FROM movies m " +
                     "JOIN shows s ON m.movie_id = s.movie_id " +
                     "LEFT JOIN bookings b ON s.show_id = b.show_id AND b.status = 'CONFIRMED' AND b.booking_date >= DATE_SUB(CURDATE(), INTERVAL ? DAY) " +
                     "LEFT JOIN booking_details bd ON b.booking_id = bd.booking_id " +
                     "GROUP BY m.movie_id, m.title " +
                     "ORDER BY total_bookings DESC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, lastDays);
            stmt.setInt(2, lastDays);
            stmt.setInt(3, lastDays);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    MovieDemand md = new MovieDemand();
                    md.movieTitle = rs.getString("title");
                    md.bookings = rs.getInt("total_bookings");
                    md.tickets = rs.getInt("total_tickets");
                    md.revenue = rs.getBigDecimal("total_revenue") != null ? rs.getBigDecimal("total_revenue") : BigDecimal.ZERO;
                    md.cancellations = rs.getInt("cancellations");
                    int seats = rs.getInt("total_seats");
                    md.occupancy = seats > 0 ? (md.tickets * 100.0) / seats : 0.0;
                    result.put(md.movieTitle, md);
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return result;
    }
    
    // ─── Theatre Demand Analytics ────────────────────────────────────────────

    public static class TheatreDemand {
        public String theatreName;
        public int shows;
        public int bookings;
        public int occupiedSeats;
        public int availableSeats;
    }
    
    public Map<String, TheatreDemand> getTheatreDemand(int lastDays) {
        Map<String, TheatreDemand> result = new LinkedHashMap<>();
        String sql = "SELECT t.theatre_name, " +
                     "  COUNT(DISTINCT s.show_id) as total_shows, " +
                     "  SUM(t.total_seats) as total_seats, " +
                     "  COUNT(DISTINCT b.booking_id) as total_bookings, " +
                     "  COUNT(bd.id) as occupied_seats " +
                     "FROM theatres t " +
                     "LEFT JOIN shows s ON t.theatre_id = s.theatre_id AND s.show_date >= DATE_SUB(CURDATE(), INTERVAL ? DAY) " +
                     "LEFT JOIN bookings b ON s.show_id = b.show_id AND b.status = 'CONFIRMED' " +
                     "LEFT JOIN booking_details bd ON b.booking_id = bd.booking_id " +
                     "GROUP BY t.theatre_id, t.theatre_name " +
                     "ORDER BY total_shows DESC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, lastDays);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    TheatreDemand td = new TheatreDemand();
                    td.theatreName = rs.getString("theatre_name");
                    td.shows = rs.getInt("total_shows");
                    td.bookings = rs.getInt("total_bookings");
                    td.occupiedSeats = rs.getInt("occupied_seats");
                    int totalSeats = rs.getInt("total_seats");
                    td.availableSeats = Math.max(0, totalSeats - td.occupiedSeats);
                    result.put(td.theatreName, td);
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return result;
    }

    // ─── Revenue Summary ─────────────────────────────────────────────────────

    public Map<String, BigDecimal> getRevenueSummary(int lastDays) {
        Map<String, BigDecimal> result = new LinkedHashMap<>();
        result.put("Successful", BigDecimal.ZERO);
        result.put("Cancelled", BigDecimal.ZERO);
        result.put("Refunded", BigDecimal.ZERO);
        result.put("Net", BigDecimal.ZERO);

        String sql = "SELECT " +
                     " (SELECT COALESCE(SUM(total_amount), 0) FROM bookings WHERE status = 'CONFIRMED' AND booking_date >= DATE_SUB(CURDATE(), INTERVAL ? DAY)) as successful, " +
                     " (SELECT COALESCE(SUM(total_amount), 0) FROM bookings WHERE status = 'CANCELLED' AND booking_date >= DATE_SUB(CURDATE(), INTERVAL ? DAY)) as cancelled, " +
                     " (SELECT COALESCE(SUM(refund_amount), 0) FROM refunds WHERE status = 'REFUND_COMPLETED' AND created_at >= DATE_SUB(CURDATE(), INTERVAL ? DAY)) as refunded";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, lastDays);
            stmt.setInt(2, lastDays);
            stmt.setInt(3, lastDays);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    BigDecimal success = rs.getBigDecimal("successful");
                    BigDecimal cancelled = rs.getBigDecimal("cancelled");
                    BigDecimal refunded = rs.getBigDecimal("refunded");
                    result.put("Successful", success);
                    result.put("Cancelled", cancelled);
                    result.put("Refunded", refunded);
                    result.put("Net", success.subtract(refunded));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return result;
    }

    // ─── Trend Data ─────────────────────────────────────────────────────────

    public Map<String, BigDecimal> getDailyRevenue(int lastDays) {
        Map<String, BigDecimal> result = new LinkedHashMap<>();
        String sql = "SELECT DATE(booking_date) AS booking_day, COALESCE(SUM(total_amount), 0) AS revenue " +
                     "FROM bookings WHERE status = 'CONFIRMED' AND booking_date >= DATE_SUB(CURDATE(), INTERVAL ? DAY) " +
                     "GROUP BY booking_day ORDER BY booking_day ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, lastDays);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getString("booking_day"), rs.getBigDecimal("revenue"));
                }
            }
        } catch (SQLException e) {}
        return result;
    }

    public Map<String, Integer> getDailyBookingCounts(int lastDays) {
        Map<String, Integer> result = new LinkedHashMap<>();
        String sql = "SELECT DATE(booking_date) AS booking_day, COUNT(*) AS cnt " +
                     "FROM bookings WHERE booking_date >= DATE_SUB(CURDATE(), INTERVAL ? DAY) " +
                     "GROUP BY booking_day ORDER BY booking_day ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, lastDays);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getString("booking_day"), rs.getInt("cnt"));
                }
            }
        } catch (SQLException e) {}
        return result;
    }

    // ─── Top Lists ──────────────────────────────────────────────────────────

    public Map<String, Integer> getTopMoviesByTickets(int topN) {
        Map<String, Integer> result = new LinkedHashMap<>();
        String sql = "SELECT m.title, COUNT(bd.id) AS tickets_sold " +
                     "FROM booking_details bd JOIN bookings b ON bd.booking_id = b.booking_id " +
                     "JOIN shows s ON b.show_id = s.show_id " +
                     "JOIN movies m ON s.movie_id = m.movie_id " +
                     "WHERE b.status = 'CONFIRMED' GROUP BY m.movie_id, m.title " +
                     "ORDER BY tickets_sold DESC LIMIT ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, topN);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) result.put(rs.getString("title"), rs.getInt("tickets_sold"));
            }
        } catch (SQLException e) {}
        return result;
    }

    public Map<String, Double> getTopRatedMovies(int topN) {
        Map<String, Double> result = new LinkedHashMap<>();
        String sql = "SELECT m.title, AVG(r.rating) AS avg_rating " +
                     "FROM reviews r JOIN movies m ON r.movie_id = m.movie_id " +
                     "WHERE r.status = 'VISIBLE' " +
                     "GROUP BY m.movie_id, m.title " +
                     "ORDER BY avg_rating DESC LIMIT ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, topN);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getString("title"), Math.round(rs.getDouble("avg_rating") * 10.0) / 10.0);
                }
            }
        } catch (SQLException e) {}
        return result;
    }

    public Map<String, BigDecimal> getTheatreRevenue() {
        Map<String, BigDecimal> result = new LinkedHashMap<>();
        String sql = "SELECT t.theatre_name, COALESCE(SUM(b.total_amount), 0) AS revenue " +
                     "FROM bookings b JOIN shows s ON b.show_id = s.show_id " +
                     "JOIN theatres t ON s.theatre_id = t.theatre_id " +
                     "WHERE b.status = 'CONFIRMED' " +
                     "GROUP BY t.theatre_id, t.theatre_name ORDER BY revenue DESC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) result.put(rs.getString("theatre_name"), rs.getBigDecimal("revenue"));
        } catch (SQLException e) {}
        return result;
    }

    public Map<String, Double> getTheatreOccupancy() {
        Map<String, Double> result = new LinkedHashMap<>();
        String sql = "SELECT t.theatre_name, " +
                     "ROUND(100.0 * COUNT(bd.id) / NULLIF(SUM(t.total_seats), 0), 1) AS occupancy_pct " +
                     "FROM theatres t " +
                     "LEFT JOIN shows s ON s.theatre_id = t.theatre_id " +
                     "LEFT JOIN bookings b ON b.show_id = s.show_id AND b.status = 'CONFIRMED' " +
                     "LEFT JOIN booking_details bd ON bd.booking_id = b.booking_id " +
                     "GROUP BY t.theatre_id, t.theatre_name " +
                     "ORDER BY occupancy_pct DESC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) result.put(rs.getString("theatre_name"), rs.getDouble("occupancy_pct"));
        } catch (SQLException e) {}
        return result;
    }

    public Map<String, Integer> getBookingsBySeatType() {
        return new LinkedHashMap<>(); // Deprecated due to schema change
    }

    // ─── Helpers ────────────────────────────────────────────────────────────

    private BigDecimal fetchDecimal(String sql) {
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) return rs.getBigDecimal(1);
        } catch (SQLException e) {}
        return BigDecimal.ZERO;
    }

    private int fetchInt(String sql) {
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) {}
        return 0;
    }
}
