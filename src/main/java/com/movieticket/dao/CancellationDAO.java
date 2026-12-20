package com.movieticket.dao;

import com.movieticket.model.Refund;
import com.movieticket.util.DatabaseConnection;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

public class CancellationDAO {

    public boolean cancelBookingTransactionally(int userId, int bookingId, BigDecimal refundAmount) {
        String updateBooking = "UPDATE bookings SET status = 'CANCELLED' WHERE booking_id = ? AND user_id = ? AND status = 'CONFIRMED'";
        String updateSeats = "UPDATE seats SET status = 'AVAILABLE' WHERE seat_id IN (SELECT seat_id FROM booking_details WHERE booking_id = ?)";
        String insertRefund = "INSERT INTO refunds (booking_id, refund_reference, refund_amount, status, processed_at) VALUES (?, ?, ?, 'REFUND_PROCESSED', NOW())";
        String cancelPoints = "UPDATE cinepoints_transactions SET status = 'CANCELLED' WHERE booking_id = ? AND status = 'PENDING'";
        String insertNotification = "INSERT INTO notifications (user_id, title, message) VALUES (?, ?, ?)";

        Connection conn = null;
        try {
            conn = DatabaseConnection.getConnection();
            conn.setAutoCommit(false);

            // 1. Update Booking Status
            try (PreparedStatement stmt = conn.prepareStatement(updateBooking)) {
                stmt.setInt(1, bookingId);
                stmt.setInt(2, userId);
                int rows = stmt.executeUpdate();
                if (rows == 0) {
                    conn.rollback();
                    return false; // Not eligible or not found
                }
            }

            // 2. Release Seats
            try (PreparedStatement stmt = conn.prepareStatement(updateSeats)) {
                stmt.setInt(1, bookingId);
                stmt.executeUpdate();
            }

            // 3. Create Refund Record
            String refundRef = "REF-CB-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            try (PreparedStatement stmt = conn.prepareStatement(insertRefund)) {
                stmt.setInt(1, bookingId);
                stmt.setString(2, refundRef);
                stmt.setBigDecimal(3, refundAmount);
                stmt.executeUpdate();
            }

            // 4. Void Pending CinePoints
            try (PreparedStatement stmt = conn.prepareStatement(cancelPoints)) {
                stmt.setInt(1, bookingId);
                stmt.executeUpdate();
            }

            // 5. Create Notification
            try (PreparedStatement stmt = conn.prepareStatement(insertNotification)) {
                stmt.setInt(1, userId);
                stmt.setString(2, "Booking Cancelled");
                stmt.setString(3, "Your booking BKG" + bookingId + " has been cancelled. Refund of ₹" + refundAmount + " processed (Ref: " + refundRef + ").");
                stmt.executeUpdate();
            }

            conn.commit();
            com.movieticket.util.RecommendationService.catalogChanged();
            return true;

        } catch (SQLException e) {
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException ex) {
                    ex.printStackTrace();
                }
            }
            e.printStackTrace();
            return false;
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                    conn.close();
                } catch (SQLException ex) {
                    ex.printStackTrace();
                }
            }
        }
    }

    public Refund getRefundByBookingId(int bookingId) {
        String sql = "SELECT * FROM refunds WHERE booking_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, bookingId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    Refund r = new Refund();
                    r.setRefundId(rs.getInt("refund_id"));
                    r.setBookingId(rs.getInt("booking_id"));
                    r.setPaymentId(rs.getInt("payment_id"));
                    r.setRefundReference(rs.getString("refund_reference"));
                    r.setRefundAmount(rs.getBigDecimal("refund_amount"));
                    r.setStatus(rs.getString("status"));
                    r.setFailureReason(rs.getString("failure_reason"));
                    
                    if (rs.getTimestamp("created_at") != null) {
                        r.setCreatedAt(rs.getTimestamp("created_at").toLocalDateTime());
                    }
                    if (rs.getTimestamp("processed_at") != null) {
                        r.setProcessedAt(rs.getTimestamp("processed_at").toLocalDateTime());
                    }
                    return r;
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }
}
