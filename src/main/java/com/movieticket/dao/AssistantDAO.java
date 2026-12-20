package com.movieticket.dao;

import com.movieticket.model.*;
import com.movieticket.service.TicketPricing;
import com.movieticket.util.DatabaseConnection;
import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.*;

/** Read-only projections. A failed lookup must never look like an empty wallet or a free seat. */
public class AssistantDAO {
    public record Wallet(int available, int pending) {}
    public record Offer(Coupon coupon, int uses) {}
    public record Screening(int movieId, String venue, LocalDateTime start, int free, BigDecimal minimum) {}
    private interface Reader<T> { T read(ResultSet rs) throws SQLException; }

    private <T> T read(String sql, Reader<T> reader, Object... args) throws SQLException {
        try (Connection db = DatabaseConnection.getAssistantConnection()) {
            db.setReadOnly(true);
            try (PreparedStatement stmt = db.prepareStatement(sql)) {
                stmt.setQueryTimeout(6);
                for (int i = 0; i < args.length; i++) stmt.setObject(i + 1, args[i]);
                try (ResultSet rows = stmt.executeQuery()) { return reader.read(rows); }
            }
        }
    }

    public List<Movie> catalog() throws SQLException {
        return read("SELECT * FROM movies ORDER BY movie_id", rows -> {
            var dao = new MovieDAO();
            var movies = new ArrayList<Movie>();
            while (rows.next()) {
                Movie m = dao.mapResultSetToMovie(rows);
                if (m.getTitle() != null && !m.getTitle().isBlank()) movies.add(m);
            }
            return movies;
        });
    }

    public Wallet wallet(int user) throws SQLException {
        // Project the same matured transactions as reconcilePendingPoints, without writing during chat.
        return read("""
                SELECT COALESCE((SELECT points_balance FROM cinepoints_wallet WHERE user_id=?),0)
                         + COALESCE(SUM(IF(show_start_time<=NOW(), points, 0)),0),
                       COALESCE(SUM(IF(show_start_time<=NOW(), 0, points)),0)
                FROM cinepoints_transactions WHERE status='PENDING' AND user_id=?
                """, rows -> {
            if (!rows.next()) throw new SQLException("Wallet unavailable");
            return new Wallet(rows.getInt(1), rows.getInt(2));
        }, user, user);
    }

    public List<Offer> coupons(int user) throws SQLException {
        return read("""
                SELECT c.*, (SELECT COUNT(*) FROM coupon_usage u WHERE u.coupon_id=c.id AND u.user_id=?) uses_by_user
                FROM coupons c WHERE c.active=1 AND NOW() BETWEEN c.start_date AND c.expiry_date
                ORDER BY c.expiry_date
                """, rows -> {
            var offers = new ArrayList<Offer>();
            var dao = new CouponDAO();
            while (rows.next()) offers.add(new Offer(dao.mapResultSetToCoupon(rows), rows.getInt("uses_by_user")));
            return offers;
        }, user);
    }

    public List<String> history(int user) throws SQLException {
        return read("""
                SELECT b.booking_id,m.title,s.show_date,s.show_time,b.status,b.total_amount
                FROM bookings b JOIN shows s ON s.show_id=b.show_id JOIN movies m ON s.movie_id=m.movie_id
                WHERE b.user_id=? ORDER BY b.booking_date DESC,b.booking_id DESC LIMIT 5
                """, rows -> {
            List<String> items = new ArrayList<>();
            while (rows.next()) items.add("#" + rows.getInt(1) + "  " + rows.getString(2) + " • "
                    + rows.getDate(3) + " " + rows.getTime(4) + " • " + rows.getString(5) + " • ₹" + rows.getBigDecimal(6));
            return items;
        }, user);
    }

    public List<String> contacts() throws SQLException {
        return read("""
                SELECT theatre_name,city,contact_number FROM theatres
                WHERE status='ACTIVE' AND TRIM(contact_number)<>'' ORDER BY theatre_name LIMIT 10
                """, rows -> {
            List<String> items = new ArrayList<>();
            while (rows.next()) items.add(rows.getString(1) + " • " + rows.getString(2) + " • " + rows.getString(3));
            return items;
        });
    }

    private static class Inventory {
        final Show show;
        final String venue;
        int seats, booked;
        final Map<String,Seat> categories = new HashMap<>();
        int free;

        Inventory(Show show, String venue) { this.show = show; this.venue = venue; }

        Screening snapshot() {
            BigDecimal price = show.getTicketPrice() == null ? null : categories.values().stream()
                    .map(s -> TicketPricing.price(s, show, seats, booked)).min(BigDecimal::compareTo).orElse(null);
            return new Screening(show.getMovieId(), venue, show.getShowDate().atTime(show.getShowTime()), free, price);
        }
    }

    public List<Screening> screenings(boolean today) throws SQLException {
        // Match the current seat selector's theatre inventory, confirmed bookings and unexpired holds.
        return read("""
                SELECT s.*, t.theatre_name,t.city,a.seat_number,a.seat_id,a.status AS seat_status,
                  EXISTS(SELECT 1 FROM bookings b JOIN booking_details d ON d.booking_id=b.booking_id
                       WHERE b.show_id=s.show_id AND b.status='CONFIRMED' AND d.seat_id=a.seat_id) AS booked,
                  EXISTS(SELECT 1 FROM seat_holds h WHERE h.show_id=s.show_id AND h.seat_id=a.seat_id
                       AND h.status='ACTIVE' AND h.expires_at>NOW()) AS held
                FROM shows s JOIN theatres t ON t.theatre_id=s.theatre_id
                JOIN movies m ON m.movie_id=s.movie_id AND m.release_date<=CURRENT_DATE
                LEFT JOIN seats a ON a.theatre_id=t.theatre_id
                WHERE s.status='ACTIVE' AND t.status='ACTIVE' AND s.show_date>=CURRENT_DATE
                  AND (s.show_date>CURRENT_DATE OR s.show_time>CURRENT_TIME) AND (NOT ? OR s.show_date=CURRENT_DATE)
                ORDER BY s.show_date,s.show_time,s.show_id
                """, rows -> {
            List<Screening> times = new ArrayList<>();
            var dao = new ShowDAO();
            Inventory group = null;
            while (rows.next()) {
                if (group == null || group.show.getShowId() != rows.getInt("show_id")) {
                    if (group != null) times.add(group.snapshot());
                    group = new Inventory(dao.mapResultSetToShow(rows), rows.getString("theatre_name")
                            + " (" + rows.getString("city") + ")");
                }
                if (rows.getObject("seat_id") == null) continue;
                group.seats++;
                if (rows.getBoolean("booked")) group.booked++;
                else if (!rows.getBoolean("held") && !"INACTIVE".equalsIgnoreCase(rows.getString("seat_status"))) {
                    Seat seat = new Seat(rows.getInt("seat_id"), group.show.getTheatreId(),
                            rows.getString("seat_number"), rows.getString("seat_status"));
                    group.free++;
                    group.categories.putIfAbsent(seat.getSeatType(), seat);
                }
            }
            if (group != null) times.add(group.snapshot());
            return times;
        }, today);
    }
}
