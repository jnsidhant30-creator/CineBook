package com.movieticket.util;

import com.movieticket.dao.BookingDAO;
import com.movieticket.dao.CancellationDAO;
import com.movieticket.dao.ShowDAO;
import com.movieticket.model.Booking;
import com.movieticket.model.Refund;
import com.movieticket.model.Show;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

public class BookingCancellationService {

    private final BookingDAO bookingDAO;
    private final ShowDAO showDAO;
    private final CancellationDAO cancellationDAO;

    public BookingCancellationService() {
        this.bookingDAO = new BookingDAO();
        this.showDAO = new ShowDAO();
        this.cancellationDAO = new CancellationDAO();
    }

    /**
     * Checks if a booking can be cancelled.
     * Must belong to user, be CONFIRMED, and the show must not have started.
     */
    public CancellationEligibilityResult checkEligibility(int bookingId, int userId) {
        Optional<Booking> optBooking = bookingDAO.getBookingByIdAndUser(bookingId, userId);
        if (optBooking.isEmpty()) {
            return new CancellationEligibilityResult(false, "Booking not found or does not belong to you.", null);
        }

        Booking booking = optBooking.get();
        if ("CANCELLED".equalsIgnoreCase(booking.getStatus())) {
            return new CancellationEligibilityResult(false, "This booking is already cancelled.", null);
        }
        if (!"CONFIRMED".equalsIgnoreCase(booking.getStatus())) {
            return new CancellationEligibilityResult(false, "Only confirmed bookings can be cancelled.", null);
        }

        Optional<Show> optShow = showDAO.getShowById(booking.getShowId());
        if (optShow.isEmpty()) {
            return new CancellationEligibilityResult(false, "Associated show details not found.", null);
        }
        Show show = optShow.get();
        
        LocalDateTime showDateTime = LocalDateTime.of(show.getShowDate(), show.getShowTime());
        if (LocalDateTime.now().isAfter(showDateTime)) {
            return new CancellationEligibilityResult(false, "Cannot cancel a booking after the show has started.", null);
        }

        return new CancellationEligibilityResult(true, "Eligible for cancellation.", booking);
    }

    public boolean cancelBooking(int userId, Booking booking) {
        // Full refund of total amount
        BigDecimal refundAmount = booking.getTotalAmount();
        return cancellationDAO.cancelBookingTransactionally(userId, booking.getBookingId(), refundAmount);
    }

    public Refund getRefundDetails(int bookingId) {
        return cancellationDAO.getRefundByBookingId(bookingId);
    }

    public static class CancellationEligibilityResult {
        public final boolean isEligible;
        public final String message;
        public final Booking booking;

        public CancellationEligibilityResult(boolean isEligible, String message, Booking booking) {
            this.isEligible = isEligible;
            this.message = message;
            this.booking = booking;
        }
    }
}
