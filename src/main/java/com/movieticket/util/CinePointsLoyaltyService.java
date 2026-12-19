package com.movieticket.util;

import com.movieticket.dao.CinePointsDAO;

public class CinePointsLoyaltyService {

    private static final int THRESHOLD_BRONZE = 0;
    private static final int THRESHOLD_SILVER = 500;
    private static final int THRESHOLD_GOLD = 1500;
    private static final int THRESHOLD_PLATINUM = 3000;

    private final CinePointsDAO cinePointsDAO;

    public CinePointsLoyaltyService() {
        this.cinePointsDAO = new CinePointsDAO();
    }

    public LoyaltyTierDetails getLoyaltyDetails(int userId) {
        int lifetimeEarned = cinePointsDAO.getLifetimeEarnedPoints(userId);

        String currentTier;
        String nextTier = "MAX LEVEL";
        int pointsNeededForNext = 0;
        int currentTierThreshold;
        int nextTierThreshold = 0;
        
        if (lifetimeEarned >= THRESHOLD_PLATINUM) {
            currentTier = "PLATINUM";
            currentTierThreshold = THRESHOLD_PLATINUM;
            nextTierThreshold = THRESHOLD_PLATINUM;
        } else if (lifetimeEarned >= THRESHOLD_GOLD) {
            currentTier = "GOLD";
            nextTier = "PLATINUM";
            pointsNeededForNext = THRESHOLD_PLATINUM - lifetimeEarned;
            currentTierThreshold = THRESHOLD_GOLD;
            nextTierThreshold = THRESHOLD_PLATINUM;
        } else if (lifetimeEarned >= THRESHOLD_SILVER) {
            currentTier = "SILVER";
            nextTier = "GOLD";
            pointsNeededForNext = THRESHOLD_GOLD - lifetimeEarned;
            currentTierThreshold = THRESHOLD_SILVER;
            nextTierThreshold = THRESHOLD_GOLD;
        } else {
            currentTier = "BRONZE";
            nextTier = "SILVER";
            pointsNeededForNext = THRESHOLD_SILVER - lifetimeEarned;
            currentTierThreshold = THRESHOLD_BRONZE;
            nextTierThreshold = THRESHOLD_SILVER;
        }

        int progressPercentage = 100;
        if (!"MAX LEVEL".equals(nextTier)) {
            int range = nextTierThreshold - currentTierThreshold;
            int earnedInTier = lifetimeEarned - currentTierThreshold;
            progressPercentage = (int) (((double) earnedInTier / range) * 100);
        }

        return new LoyaltyTierDetails(
                currentTier,
                nextTier,
                lifetimeEarned,
                pointsNeededForNext,
                progressPercentage
        );
    }

    public static class LoyaltyTierDetails {
        public final String currentTier;
        public final String nextTier;
        public final int lifetimeEarnedPoints;
        public final int pointsNeededForNextTier;
        public final int progressPercentage;

        public LoyaltyTierDetails(String currentTier, String nextTier, int lifetimeEarnedPoints, int pointsNeededForNextTier, int progressPercentage) {
            this.currentTier = currentTier;
            this.nextTier = nextTier;
            this.lifetimeEarnedPoints = lifetimeEarnedPoints;
            this.pointsNeededForNextTier = pointsNeededForNextTier;
            this.progressPercentage = progressPercentage;
        }
    }
}
