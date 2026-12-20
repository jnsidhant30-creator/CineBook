package com.movieticket.service;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Pattern;

record AssistantQuery(String text, Language lang) {
    enum Language {
        EN, HI, MIX;
        String say(String english, String hindi, String hinglish) {
            return switch (this) { case HI -> hindi; case MIX -> hinglish; default -> english; };
        }
    }

    static AssistantQuery parse(String raw) {
        String text = raw.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        Language language = text.matches(".*\\p{InDevanagari}.*") ? Language.HI
                : text.matches(".*\\b(mujhe|kaun|aaj|koi|hai|hain|kitne|mere|mera|kaise|batao|karo|dikhao|chahiye|kya|wali|waali)\\b.*")
                ? Language.MIX : Language.EN;
        for (int i = 0; i <= 9; i++) text = text.replace((char)('०'+i), (char)('0'+i));
        return new AssistantQuery(text, language);
    }

    boolean has(String pattern) {
        return Pattern.compile("(?U)(?<![\\p{L}\\p{M}\\d])(?:" + pattern + ")(?![\\p{L}\\p{M}\\d])").matcher(text).find();
    }

    String group(String pattern) {
        var m = Pattern.compile(pattern).matcher(text);
        return m.find() ? m.group(1) : null;
    }

    BigDecimal amount() {
        String value = group("(?:₹|\\b(?:rs\\.?|inr|under|below|within|budget(?: of)?|worth|up to|upto))\\s*(\\d{1,7}(?:\\.\\d{1,2})?)(?!\\d)");
        if (value == null) value = group("(\\d{1,7}(?:\\.\\d{1,2})?)\\s*(?:rupees|rs|रुपये|रुपए|से कम)");
        if (value == null && has("coupon|coupons|offers?|cine ?points?|wallet|redeem|discount"))
            value = group("\\b(?:for|on)\\s+(\\d{1,7}(?:\\.\\d{1,2})?)\\b");
        return value == null ? null : new BigDecimal(value);
    }

    String genre() {
        if (has("action|एक्शन|ऐक्शन")) return "action";
        if (has("comedy|funny|कॉमेडी|हास्य|मजेदार|मज़ेदार")) return "comedy";
        if (has("sci[ -]?fi|science fiction|साइंस फिक्शन")) return "science fiction";
        if (has("romantic|romance|रोमांटिक")) return "romance";
        if (has("horror|scary|डरावनी|हॉरर")) return "horror";
        if (has("thrillers?|थ्रिलर")) return "thriller";
        if (has("drama|ड्रामा")) return "drama";
        if (has("animated|animation|एनिमेशन")) return "animation";
        return group("\\b(crime|adventure|mystery|fantasy|war|history|music|documentary|western)\\b");
    }

    String language() {
        if (has("हिंदी|हिन्दी|bollywood")) return "hindi";
        if (has("अंग्रेजी|अंग्रेज़ी")) return "english";
        return group("\\b(english|hindi|tamil|telugu|malayalam|kannada|bengali|punjabi|marathi|gujarati|korean|spanish|japanese|german|french)\\b");
    }

    boolean today() { return has("today|aaj|आज"); }
    boolean shows() { return today() || has("seats?|show ?times?|shows|showing|theat(?:er|re)s?|cinemas?|prices?|cost|available|availability|tickets?|शो|सीट|सीटें|दाम|उपलब्ध|थिएटर|टिकट"); }

    String help() {
        if (has("cancel|cancellation|refund|रद्द|कैंसिल|रिफंड"))
            return lang.say("Open Bookings, select your confirmed booking before showtime, then choose Cancel Booking. Review the refund before confirming. Nothing was cancelled.",
                    "Bookings में शो से पहले कन्फर्म बुकिंग चुनें। Cancel Booking दबाकर रिफंड देखें और फिर पुष्टि करें। कोई बुकिंग रद्द नहीं हुई।",
                    "Bookings mein show se pehle confirmed booking chunein. Cancel Booking par refund dekh kar confirm karein. Abhi kuch cancel nahi hua.");
        if (has("qr|digital|receipt|download|क्यूआर|डिजिटल"))
            return lang.say("Open Bookings, select the ticket and choose View Digital Receipt to see the QR code. Keep it private.",
                    "Bookings में टिकट चुनें और QR कोड के लिए View Digital Receipt खोलें। इसे निजी रखें।",
                    "Bookings mein ticket chunein aur QR ke liye View Digital Receipt kholein. Ise private rakhein.");
        if (has("theme|dark mode|light mode|थीम"))
            return lang.say("Use the theme selector near the bottom of the sidebar. Choose Dark, Light or Default / System.",
                    "साइडबार के नीचे थीम सूची से Dark, Light या Default / System चुनें।",
                    "Sidebar ke neeche theme menu se Dark, Light ya Default / System chunein.");
        if (has("favou?rites?|watch ?list|वॉचलिस्ट|पसंदीदा"))
            return lang.say("Open Movie Details. Use the heart to toggle Favorites or the watchlist button to save a movie for later. Open Watchlist from the sidebar.",
                    "Movie Details में दिल से Favorites बदलें या Watchlist में सेव करें। साइडबार से Watchlist खोलें।",
                    "Movie Details mein heart se Favorites badlein ya Watchlist mein save karein. Sidebar se Watchlist kholein.");
        if (has("book|booking|payment|pay|purchase|बुक|बुकिंग|भुगतान") && !history())
            return lang.say("Choose a movie in Browse Movies, then Book Tickets. Pick a show and seats, review the total, apply eligible discounts and confirm payment yourself. Chat cannot book or pay.",
                    "Browse Movies में फ़िल्म और Book Tickets चुनें। शो और सीट चुनकर कुल राशि देखें, छूट लगाएँ और भुगतान खुद करें। चैट से बुकिंग नहीं होती।",
                    "Browse Movies mein movie aur Book Tickets chunein. Show aur seats select karke total dekhein, discount lagayein aur khud payment confirm karein.");
        if (has("how|kaise|कैसे") && has("trailer|ट्रेलर"))
            return lang.say("Open Movie Details and choose Watch Trailer. If no official link is available, the dialog offers a YouTube search.",
                    "Movie Details में Watch Trailer चुनें। लिंक न मिलने पर YouTube पर खोजें।",
                    "Movie Details mein Watch Trailer chunein. Link na mile to YouTube par search karein.");
        return null;
    }

    String genreWithoutHistory() {
        String genre=genre();
        return history() && "history".equals(genre) ? null : genre;
    }

    boolean personalRequest() { return has("suggest|recommend|recommended|recommendations?|based on|सुझाओ|pasand"); }

    boolean personal() {
        return personalRequest() && (history() || has("my taste|watch ?list|favou?rites?|meri pasand|मेरी पसंद"));
    }

    boolean history() {
        return has("bookings|booking history|my booking|past tickets|my tickets|मेरी बुकिंग|बुकिंग हिस्ट्री|मेरे टिकट|meri booking|mere tickets");
    }
}
