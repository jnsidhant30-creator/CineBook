package com.movieticket.service;

import com.movieticket.dao.CouponDAO;
import com.movieticket.model.Coupon;
import com.movieticket.util.CouponService;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class DynamicCouponSuggestionService {

    private final CouponDAO couponDAO;
    private final CouponService couponService;

    public DynamicCouponSuggestionService() {
        this.couponDAO = new CouponDAO();
        this.couponService = new CouponService();
    }

    /**
     * Gets a list of valid, recommended coupons for the given booking context.
     */
    public List<CouponSuggestion> getSuggestedCoupons(int userId, BigDecimal subtotal) {
        List<Coupon> allCoupons = couponDAO.getAllCoupons();
        List<CouponSuggestion> suggestions = new ArrayList<>();

        if (allCoupons == null || allCoupons.isEmpty()) {
            return suggestions;
        }

        for (Coupon c : allCoupons) {
            CouponService.CouponValidationResult result = couponService.validateCoupon(c.getCode(), userId, subtotal);
            if (result.isValid()) {
                BigDecimal discountAmt = couponService.calculateDiscount(result.getCoupon(), subtotal);
                if (discountAmt.compareTo(BigDecimal.ZERO) > 0) {
                    suggestions.add(new CouponSuggestion(result.getCoupon(), discountAmt));
                }
            }
        }

        // Rank suggestions by highest discount amount
        suggestions.sort((a, b) -> b.getDiscountAmount().compareTo(a.getDiscountAmount()));

        // Return top 3
        if (suggestions.size() > 3) {
            return suggestions.subList(0, 3);
        }
        return suggestions;
    }

    public static class CouponSuggestion {
        private final Coupon coupon;
        private final BigDecimal discountAmount;

        public CouponSuggestion(Coupon coupon, BigDecimal discountAmount) {
            this.coupon = coupon;
            this.discountAmount = discountAmount;
        }

        public Coupon getCoupon() {
            return coupon;
        }

        public BigDecimal getDiscountAmount() {
            return discountAmount;
        }
    }
}
