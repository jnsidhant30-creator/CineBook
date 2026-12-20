package com.movieticket.service;

import com.movieticket.dao.AssistantDAO;
import com.movieticket.util.*;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.*;

final class AssistantAccounts {
    private final AssistantDAO db;
    AssistantAccounts(AssistantDAO db) { this.db = db; }

    String answer(AssistantQuery q, int user) throws SQLException {
        var l = q.lang();
        if (q.has("coupons?|promo|offers?|कूपन|ऑफर|promocode")) return coupons(q, user);
        if (q.has("cine ?points?|points?|wallet|redeem|redemption|सिनेपॉइंट्स|सिनेपॉइंट|पॉइंट्स|अंक|वॉलेट")) {
            var w = db.wallet(user);
            String result = l.say("Available", "उपलब्ध", "Available") + " CinePoints  " + w.available()
                    + "  •  " + l.say("Pending", "लंबित", "Pending") + "  " + w.pending()
                    + l.say("\nPending points unlock at showtime. Redeem in blocks of 100 for ₹50 each.",
                    "\nशो शुरू होने पर लंबित अंक मिलेंगे। हर 100 अंकों पर ₹50 की छूट है।",
                    "\nShow shuru hone par pending points milenge. Har 100 points par ₹50 off.");
            BigDecimal amount = q.amount();
            if (amount == null) return result + l.say(" Include the payable amount for an estimate.",
                    " अनुमान के लिए देय राशि लिखें।"," Estimate ke liye payable amount batayein.");
            var service = new CinePointsService();
            int use = service.calculateMaxRedeemablePoints(w.available(), amount);
            return result + l.say("\nEstimated discount on ₹", "\nअनुमानित छूट, राशि ₹", "\nEstimated chhoot ₹")
                    + amount + " → ₹" + service.calculateDiscount(use).min(amount) + " (" + use + " CinePoints)";
        }
        if (q.personal()) return null;
        String help = q.help();
        if (help != null) return help;
        if (q.history()) {
            List<String> rows = db.history(user);
            return rows.isEmpty() ? l.say("No bookings found.", "कोई बुकिंग नहीं मिली।","Koi booking nahi mili.")
                    : l.say("Your latest bookings", "आपकी हाल की बुकिंग", "Aapki recent bookings") + "\n" + String.join("\n", rows);
        }
        if (q.has("support|contact|helpline|सहायता|संपर्क")) {
            var contacts = db.contacts();
            return contacts.isEmpty() ? l.say("No support number is listed. Ask the theatre box office.",
                    "संपर्क नंबर उपलब्ध नहीं है। थिएटर के टिकट काउंटर पर पूछें।","Number listed nahi hai. Theatre counter par poochhein.")
                    : l.say("Theatre contacts", "थिएटर संपर्क", "Theatre se sampark") + "\n" + String.join("\n", contacts);
        }
        return null;
    }

    private String coupons(AssistantQuery q, int user) throws SQLException {
        var l = q.lang();
        BigDecimal amount = q.amount();
        var service = new CouponService();
        var offers = db.coupons(user);
        List<String> items = new ArrayList<>();
        for (var offer : offers) {
            var c = offer.coupon();
            BigDecimal minimum = Objects.requireNonNullElse(c.getMinBookingAmount(), BigDecimal.ZERO);
            if (!service.validate(c, minimum, offer::uses).isValid()) continue;
            boolean qualifies = amount == null || service.validate(c, amount, offer::uses).isValid();
            String value = "PERCENTAGE".equalsIgnoreCase(c.getDiscountType()) ? c.getDiscountValue() + "%" : "₹" + c.getDiscountValue();
            String line = c.getCode() + "  •  " + value
                    + l.say(" off, minimum ₹", " छूट, न्यूनतम ₹", " off, minimum ₹") + minimum
                    + (c.getMaxDiscount() != null && c.getMaxDiscount().signum() > 0
                        ? l.say(", cap ₹", ", अधिकतम ₹", ", max ₹") + c.getMaxDiscount() : "")
                    + l.say(", expires ", ", समाप्ति ", ", expiry ") + c.getExpiryDate().toString().replace('T',' ')
                    + (c.isAllowCinepoints() ? l.say(" • CinePoints allowed"," • CinePoints मान्य"," • CinePoints allowed")
                    : l.say(" • No CinePoints"," • CinePoints अमान्य"," • CinePoints nahi"))
                    + (c.getPerUserLimit() == null ? "" : l.say(" • uses left ", " • शेष उपयोग ", " • uses baaki ") + (c.getPerUserLimit()-offer.uses()));
            if (amount != null) line += qualifies ? l.say(" • eligible, save ₹", " • पात्र, बचत ₹", " • eligible, bachat ₹")
                    + service.calculateDiscount(c, amount) : l.say(" • below minimum", " • राशि कम है", " • amount kam hai");
            items.add(line);
            if (items.size() == 8) break;
        }
        if (items.isEmpty()) return l.say("No active coupons available for your account. Check again at payment.",
                "आपके खाते के लिए कोई सक्रिय कूपन नहीं है। भुगतान के समय फिर देखें।",
                "Aapke account ke liye koi active coupon nahi hai. Payment par dobara check karein.");
        return (amount == null ? l.say("Active offers subject to minimum spend. Include your subtotal to check eligibility.",
                "सक्रिय ऑफर के लिए न्यूनतम राशि ज़रूरी है। जाँच के लिए राशि लिखें।",
                "Active offers ke liye minimum spend zaroori hai. Eligibility ke liye amount batayein.") :
                l.say("Offers for ₹","ऑफर, राशि ₹","Offers ₹") + amount) + "\n" + String.join("\n", items);
    }
}
