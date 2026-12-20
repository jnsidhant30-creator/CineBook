package com.movieticket.service;

import com.movieticket.model.Seat;
import com.movieticket.model.Show;
import java.math.BigDecimal;

public final class TicketPricing {
    private TicketPricing() {}

    public static BigDecimal price(Seat seat, Show show, int totalSeats, int bookedSeats) {
        if (show == null) return BigDecimal.ZERO;

        BigDecimal basePrice = show.getTicketPrice() != null ? show.getTicketPrice() : BigDecimal.ZERO;
        String type = seat.getSeatType() != null ? seat.getSeatType().toUpperCase() : "REGULAR";

        BigDecimal catPrice = basePrice;
        if ("PREMIUM".equals(type)) {
            catPrice = show.getPremiumPrice() != null ? show.getPremiumPrice() : basePrice.add(new BigDecimal("50.00"));
        } else if ("VIP".equals(type)) {
            catPrice = show.getVipPrice() != null ? show.getVipPrice() : basePrice.add(new BigDecimal("100.00"));
        }

        // 1. Weekend Surcharge (+10%)
        if (show.getShowDate() != null) {
            java.time.DayOfWeek day = show.getShowDate().getDayOfWeek();
            if (day == java.time.DayOfWeek.SATURDAY || day == java.time.DayOfWeek.SUNDAY) {
                catPrice = catPrice.add(catPrice.multiply(new BigDecimal("0.10")));
            }
        }

        // 2. Demand Surcharge
        if (totalSeats > 0) {
            double occ = (bookedSeats * 100.0) / totalSeats;
            if (occ > 80) {
                catPrice = catPrice.add(catPrice.multiply(new BigDecimal("0.20")));
            } else if (occ > 60) {
                catPrice = catPrice.add(catPrice.multiply(new BigDecimal("0.10")));
            } else if (occ > 30) {
                catPrice = catPrice.add(catPrice.multiply(new BigDecimal("0.05")));
            }
        }

        return catPrice.setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
