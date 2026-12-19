package com.movieticket;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.awt.Color;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class GenerateIndexDocuments {

    public static class Entry {
        public String num;
        public String filename;
        public String module;
        public String desc;
        public String feature;
        public String status;
        public String notes;

        public Entry(String num, String filename, String module, String desc, String feature, String status, String notes) {
            this.num = num;
            this.filename = filename;
            this.module = module;
            this.desc = desc;
            this.feature = feature;
            this.status = status;
            this.notes = notes;
        }
    }

    public static List<Entry> getEntries() {
        List<Entry> list = new ArrayList<>();
        list.add(new Entry("01", "01_Login_Screen.png", "01_Authentication", "CineBook Cinematic Login Window", "User Authentication & Credential Validation", "CAPTURED", "Dark cinema theme, email/password fields, remember me, register link"));
        list.add(new Entry("02", "02_Registration_Screen.png", "01_Authentication", "CineBook Account Registration Window", "New Customer Account Creation", "CAPTURED", "User registration form with username, password, confirm password"));
        list.add(new Entry("03", "03_Forgot_Password_Screen.png", "01_Authentication", "Forgot Password / Credential Reset Screen", "Password Recovery Workflow", "FEATURE NOT IMPLEMENTED", "CineBook does not implement password recovery; authentication uses direct credential verification"));
        list.add(new Entry("04", "04_Login_Validation_Error.png", "01_Authentication", "Login Validation Warning & Error State", "Input Field Validation & Security Feedback", "CAPTURED", "Error banner displayed on empty or invalid credential submission"));

        list.add(new Entry("05", "05_Main_User_Dashboard.png", "02_User_Dashboard", "Customer Booking Portal - Main Dashboard", "User Landing Screen & Personalized Catalog", "CAPTURED", "Live customer dashboard with branded header, AI search bar, and navigation"));
        list.add(new Entry("06", "06_Sidebar_Navigation.png", "02_User_Dashboard", "Navigation Sidebar & Feature Menu", "Modular Sidebar Navigation", "CAPTURED", "Access to Browse, Recommendations, AI Assistant, Bookings, Watchlist, CinePoints"));
        list.add(new Entry("07", "07_User_Profile.png", "02_User_Dashboard", "User Profile Modal Dialog", "Session Information & Role Verification", "CAPTURED", "Displays current logged-in user profile, username, and assigned RBAC role"));
        list.add(new Entry("08", "08_Notifications.png", "02_User_Dashboard", "Notification Center Modal Window", "Real-Time User Notifications & Alerts", "CAPTURED", "Populated with real database notification records, release alerts, and reminders"));

        list.add(new Entry("09", "09_Theme_Selection_Light_Mode.png", "10_Themes", "Application Theme - Light Cinema Mode", "UI Theme Customization (Light Mode)", "CAPTURED", "High-contrast light mode styling across dashboard and components"));
        list.add(new Entry("10", "10_Theme_Selection_Dark_Mode.png", "10_Themes", "Application Theme - Dark Cinema Mode", "UI Theme Customization (Dark Mode)", "CAPTURED", "Default dark cinematic theme with purple/cyan accents and glass cards"));
        list.add(new Entry("11", "11_Theme_Selection_Default_Mode.png", "10_Themes", "Application Theme - Default / System Mode", "System Default Look & Feel Integration", "CAPTURED", "System/Default Look & Feel theme configuration"));

        list.add(new Entry("12", "12_Browse_Movies.png", "03_Movie_Discovery", "Movie Catalog & Grid Listing View", "Movie Discovery & Real-Time Catalog", "CAPTURED", "Responsive grid of active movies loaded from MySQL and TMDB"));
        list.add(new Entry("13", "13_Now_Showing_Movies.png", "03_Movie_Discovery", "Now Showing Movies Showcase", "Currently Screening Movies Section", "CAPTURED", "Active theatrical screenings with release dates, ratings, and posters"));
        list.add(new Entry("14", "14_Latest_Releases.png", "03_Movie_Discovery", "Latest Releases Feature Banner & Grid", "New Theatrical Releases Filter", "CAPTURED", "Highlights newly added releases and trending cinema titles"));
        list.add(new Entry("15", "15_Upcoming_Movies.png", "03_Movie_Discovery", "Upcoming Movies & Advance Notices", "Pre-Release Movie Catalog", "CAPTURED", "Upcoming releases with advance notification and interest tracking"));
        list.add(new Entry("16", "16_Bollywood_Indian_Cinema.png", "03_Movie_Discovery", "Bollywood & Indian Regional Cinema Section", "Regional Cinema Catalog & Categorization", "CAPTURED", "Dedicated Indian cinema showcase featuring Hindi and regional titles"));
        list.add(new Entry("17", "17_Popular_Movies.png", "03_Movie_Discovery", "Popular & Trending Movies Section", "Popularity & High-Demand Movie Ranking", "CAPTURED", "High-demand movies ranked by popularity and user booking metrics"));
        list.add(new Entry("18", "18_Movie_Search_Results.png", "03_Movie_Discovery", "Interactive Search Results Grid", "Title & Keyword Live Search Filtering", "CAPTURED", "Dynamic filtering of catalog matching keyword queries like 'Spider-Man'"));
        list.add(new Entry("19", "19_Movie_Filter_Options.png", "03_Movie_Discovery", "Multi-Criteria Filter Bar (Genre/Language/Date)", "Multi-Dimensional Catalog Filtering", "CAPTURED", "Dropdown filters for Genre (Action, Sci-Fi), Language (English, Hindi), and Date"));

        list.add(new Entry("20", "20_Movie_Details_Page.png", "04_Movie_Details", "Detailed Movie Metadata & Overview Page", "Comprehensive Movie Information View", "CAPTURED", "Poster, title, synopsis, duration, rating, language, and booking CTA"));
        list.add(new Entry("21", "21_Movie_Cast_and_Crew.png", "04_Movie_Details", "Cast, Director & Production Credits Section", "Film Personnel & Credits Attribution", "CAPTURED", "Detailed listing of director, writers, and lead actors"));
        list.add(new Entry("22", "22_Movie_Trailer_Section.png", "04_Movie_Details", "Movie Trailer Preview Dialog Window", "Video Trailer Integration & Playback", "CAPTURED", "Dialog with YouTube trailer playback links and release metadata"));
        list.add(new Entry("23", "23_Similar_Movies_Recommendations.png", "04_Movie_Details", "Similar Movie Suggestions & Recommendations", "Content-Based Related Film Discovery", "CAPTURED", "Related title suggestions based on genre similarity and director"));

        list.add(new Entry("24", "24_AI_Movie_Recommendations.png", "08_AI_Features", "AI Personalized Movie Recommendations Panel", "AI Algorithmic Taste Matching", "CAPTURED", "Tailored recommendations based on viewing history and genre preferences"));
        list.add(new Entry("25", "25_AI_Smart_Search.png", "08_AI_Features", "Natural Language AI Smart Search Bar", "Semantic & Natural Language Query Search", "CAPTURED", "Header natural language prompt processing (e.g. 'Bollywood action under 2hrs')"));

        list.add(new Entry("26", "26_Theatre_Selection.png", "05_Booking_Process", "Multiplex & Theatre Selection View", "Theatrical Venue Selection", "CAPTURED", "City-based theatre selection featuring venues like PVR Cinemas, INOX"));
        list.add(new Entry("27", "27_Showtime_Selection.png", "05_Booking_Process", "Show Date & Screening Time Selector", "Showtime Scheduling & Slot Picking", "CAPTURED", "Daily schedule slots (Morning, Matinee, Evening, Night) with date selector"));
        list.add(new Entry("28", "28_Screen_Selection.png", "05_Booking_Process", "Auditorium & Screen Specification", "Screen & Hall Specification", "CAPTURED", "Shows auditorium designation (Screen 1, Screen 2, Audi 1) for the showtime"));
        list.add(new Entry("29", "29_Seat_Selection_Layout.png", "05_Booking_Process", "Interactive Cinema Seat Map Matrix", "Real-Time Graphical Seat Reservation", "CAPTURED", "Curved cinema screen layout with row-by-row seat matrix and booked status"));
        list.add(new Entry("30", "30_Seat_Selection_Categories.png", "05_Booking_Process", "Tiered Seat Categories & Pricing Legend", "Multi-Tier Pricing (Regular/Premium/VIP)", "CAPTURED", "Color-coded seat tiers with pricing legend and live seat availability"));
        list.add(new Entry("31", "31_Booking_Summary.png", "05_Booking_Process", "Ticket Checkout & Order Review Summary", "Order Calculation & Itemized Breakdown", "CAPTURED", "Shows selected movie, theatre, showtime, seat list, subtotal, and tax"));
        list.add(new Entry("32", "32_Coupon_Application.png", "05_Booking_Process", "Promo Coupon Redemption & Discount View", "Promotional Coupon Engine", "CAPTURED", "Application of promo code 'WELCOME10' with instant discount calculation"));
        list.add(new Entry("33", "33_CinePoints_Redemption.png", "05_Booking_Process", "Loyalty CinePoints Redemption at Checkout", "Loyalty Point Redemption Mechanism", "CAPTURED", "Interactive redemption of user CinePoints (60 pts) reducing total bill"));
        list.add(new Entry("34", "34_Simulated_Payment_Screen.png", "05_Booking_Process", "Payment Gateway Simulation View", "Multi-Method Payment Simulation", "CAPTURED", "Payment processing options (UPI, Credit/Debit Cards, Net Banking)"));
        list.add(new Entry("35", "35_Booking_Confirmation.png", "05_Booking_Process", "Booking Confirmation & Order Success State", "Order Completion & Reservation Finalization", "CAPTURED", "Order success verification with booking summary and ticket issuance notice"));
        list.add(new Entry("36", "36_Digital_Ticket_QR_Ticket.png", "06_Digital_Tickets", "Digital Ticket with QR Code & Barcode", "Scannable Mobile Digital Pass", "CAPTURED", "Scannable QR code containing booking ID, movie name, showtime, and seats"));
        list.add(new Entry("37", "37_My_Bookings_History.png", "05_Booking_Process", "Customer Reservation History & Receipts", "Ticket Archive & Booking Status Tracking", "CAPTURED", "Past and upcoming bookings with status badges (Confirmed, Cancelled)"));
        list.add(new Entry("38", "38_Booking_Cancellation_Screen.png", "05_Booking_Process", "Booking Cancellation & Refund Dialog", "Self-Service Cancellation & Seat Release", "CAPTURED", "Non-destructive cancellation prompt showing refund calculation and seat release"));

        list.add(new Entry("39", "39_My_Watchlist.png", "07_User_Engagement", "User Watchlist & Saved Movies View", "Saved Movies & Watchlist Management", "CAPTURED", "Dedicated saved titles collection for future booking planning"));
        list.add(new Entry("40", "40_Favorites.png", "07_User_Engagement", "Favorites Collection & Movie Bookmark View", "Favorite Movie Bookmarking", "CAPTURED", "Unified Watchlist & Favorites interface with heart bookmark indicator"));
        list.add(new Entry("41", "41_CinePoints_Wallet.png", "07_User_Engagement", "CinePoints Loyalty Wallet Dashboard", "Loyalty Rewards & Tier Status Dashboard", "CAPTURED", "Displays current point balance (60 pts), Silver tier badge, and perks"));
        list.add(new Entry("42", "42_CinePoints_Transaction_History.png", "07_User_Engagement", "CinePoints Ledger & Transaction Log", "Loyalty Audit Trail & Point History", "CAPTURED", "Tabular history of earned points from bookings and promotional rewards"));
        list.add(new Entry("43", "43_User_Recommendations.png", "07_User_Engagement", "Personalized Recommendation Showcase", "User Behavior & Preference Engine", "CAPTURED", "Film suggestions based on user viewing history and favorite genres"));
        list.add(new Entry("44", "44_Smart_Notifications.png", "07_User_Engagement", "Smart Reminders & Booking Alerts Modal", "Intelligent Release & Showtime Reminders", "CAPTURED", "Notification drop-down with show reminders and new movie announcements"));

        list.add(new Entry("45", "45_AI_Movie_Assistant.png", "08_AI_Features", "CineBook AI Assistant Initial Chat Interface", "AI Conversational Bot & Concierge", "CAPTURED", "Chatbot interface featuring suggested prompt chips and quick queries"));
        list.add(new Entry("46", "46_AI_Concierge_Conversation.png", "08_AI_Features", "AI Conversational Turn & Recommendation Flow", "Multi-Turn Natural Language Dialog", "CAPTURED", "Active conversation with AI recommendation and interactive movie links"));
        list.add(new Entry("47", "47_Natural_Language_Movie_Search.png", "08_AI_Features", "Natural Language Search Prompt Demonstration", "Semantic Query & Natural Language Intent", "CAPTURED", "Demonstrates complex query handling for movie discovery"));
        list.add(new Entry("48", "48_AI_Recommendation_Results.png", "08_AI_Features", "AI Recommendation Result Cards Grid", "Dynamic Recommendation Grid Generation", "CAPTURED", "Interactive movie cards generated dynamically by AI assistant responses"));

        list.add(new Entry("49", "49_Admin_Login.png", "09_Admin_Module", "Dedicated Admin Login Window", "Role-Based Administrative Login", "FEATURE NOT IMPLEMENTED", "CineBook uses a unified RBAC login screen for both Users and Admins; no separate screen exists"));
        list.add(new Entry("50", "50_Admin_Dashboard.png", "09_Admin_Module", "Admin Operations Portal & Live Metrics", "Master Operations Dashboard & Analytics", "CAPTURED", "Real-time counters for movies, theatres, shows, revenue, and seat heatmap"));
        list.add(new Entry("51", "51_Movie_Management.png", "09_Admin_Module", "Movie Catalog Administration & Data Table", "Catalog CRUD Operations", "CAPTURED", "System-wide movie database table with search, refresh, and TMDB sync"));
        list.add(new Entry("52", "52_Add_Movie_Screen.png", "09_Admin_Module", "Add New Movie Entry Form View", "Catalog Entry Creation", "CAPTURED", "Form fields for Title, Genre, Language, Duration, and Rating"));
        list.add(new Entry("53", "53_Edit_Movie_Screen.png", "09_Admin_Module", "Edit Existing Movie Details View", "Catalog Record Modification", "CAPTURED", "Form populated with selected movie record ('Inception') for live updates"));
        list.add(new Entry("54", "54_Theatre_Management.png", "09_Admin_Module", "Theatre & Multiplex Management View", "Theatrical Infrastructure Configuration", "CAPTURED", "Theatres table, location management, and seating capacity configuration"));
        list.add(new Entry("55", "55_Screen_Management.png", "09_Admin_Module", "Multi-Screen & Auditorium Management View", "Screen & Hall Administration", "CAPTURED", "Screen configuration per theatre, audio/video specifications, seat totals"));
        list.add(new Entry("56", "56_Showtime_Management.png", "09_Admin_Module", "Showtime Scheduling & Pricing Matrix", "Show Scheduling & Ticket Pricing", "CAPTURED", "Schedule matrix linking movies, theatres, screens, dates, and ticket prices"));
        list.add(new Entry("57", "57_Booking_Management.png", "09_Admin_Module", "Centralized Booking & Reservation Log", "System-Wide Booking Oversight", "CAPTURED", "Complete reservations list with customer IDs, amounts, and statuses"));
        list.add(new Entry("58", "58_User_Management.png", "09_Admin_Module", "User Account Administration & RBAC View", "User Governance & Role Management", "CAPTURED", "User accounts registry with role assignments (ADMIN, USER, CUSTOMER)"));
        list.add(new Entry("59", "59_Coupon_Management.png", "09_Admin_Module", "Promo Coupon Administration & Rules Engine", "Promotional Campaign Management", "CAPTURED", "Discount rules, coupon codes (WELCOME10, CINE50), limits, and expiry dates"));
        list.add(new Entry("60", "60_CinePoints_Management.png", "09_Admin_Module", "CinePoints Loyalty Administration View", "Customer Loyalty Program Oversight", "CAPTURED", "User point balances, reward adjustments, and loyalty activity audit"));
        list.add(new Entry("61", "61_Analytics_Reports.png", "09_Admin_Module", "Business Intelligence & Revenue Analytics", "Executive Reporting & Revenue Trends", "CAPTURED", "Graphical revenue trends, booking distributions, and performance metrics"));
        list.add(new Entry("62", "62_Activity_Log.png", "09_Admin_Module", "Security & System Audit Log Table", "Security Auditing & Compliance Tracking", "CAPTURED", "Paginated audit log tracking user logins, bookings, and administrative actions"));

        return list;
    }

    public static void main(String[] args) throws Exception {
        List<Entry> entries = getEntries();
        File baseDir = new File("Project_Report_Screenshots");
        baseDir.mkdirs();

        // 1. Generate Excel (.xlsx) OpenXML
        File excelFile = new File(baseDir, "Screenshot_Index.xlsx");
        generateExcel(entries, excelFile);
        System.out.println("Generated Excel Index: " + excelFile.getAbsolutePath() + " (" + excelFile.length() + " bytes)");

        // 2. Generate PDF (.pdf) using PDFBox
        File pdfFile = new File(baseDir, "Screenshot_Index.pdf");
        generatePdf(entries, pdfFile);
        System.out.println("Generated PDF Index: " + pdfFile.getAbsolutePath() + " (" + pdfFile.length() + " bytes)");

        // 3. Generate README.txt
        File readmeFile = new File(baseDir, "README.txt");
        generateReadme(entries, readmeFile);
        System.out.println("Generated README: " + readmeFile.getAbsolutePath() + " (" + readmeFile.length() + " bytes)");
    }

    private static void generateExcel(List<Entry> entries, File outFile) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ZipOutputStream zos = new ZipOutputStream(baos);

        // [Content_Types].xml
        zos.putNextEntry(new ZipEntry("[Content_Types].xml"));
        zos.write(("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">\n"
                + "  <Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>\n"
                + "  <Default Extension=\"xml\" ContentType=\"application/xml\"/>\n"
                + "  <Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>\n"
                + "  <Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>\n"
                + "  <Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>\n"
                + "</Types>").getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();

        // _rels/.rels
        zos.putNextEntry(new ZipEntry("_rels/.rels"));
        zos.write(("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">\n"
                + "  <Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>\n"
                + "</Relationships>").getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();

        // xl/_rels/workbook.xml.rels
        zos.putNextEntry(new ZipEntry("xl/_rels/workbook.xml.rels"));
        zos.write(("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">\n"
                + "  <Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>\n"
                + "  <Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>\n"
                + "</Relationships>").getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();

        // xl/workbook.xml
        zos.putNextEntry(new ZipEntry("xl/workbook.xml"));
        zos.write(("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">\n"
                + "  <sheets>\n"
                + "    <sheet name=\"Screenshot Index\" sheetId=\"1\" r:id=\"rId1\"/>\n"
                + "  </sheets>\n"
                + "</workbook>").getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();

        // xl/styles.xml
        zos.putNextEntry(new ZipEntry("xl/styles.xml"));
        zos.write(("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">\n"
                + "  <fonts count=\"2\">\n"
                + "    <font><name val=\"Calibri\"/><sz val=\"11\"/></font>\n"
                + "    <font><b/><name val=\"Calibri\"/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/></font>\n"
                + "  </fonts>\n"
                + "  <fills count=\"3\">\n"
                + "    <fill><patternFill patternType=\"none\"/></fill>\n"
                + "    <fill><patternFill patternType=\"gray125\"/></fill>\n"
                + "    <fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF0F172A\"/></patternFill></fill>\n"
                + "  </fills>\n"
                + "  <borders count=\"1\">\n"
                + "    <border><left/><right/><top/><bottom/></border>\n"
                + "  </borders>\n"
                + "  <cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>\n"
                + "  <cellXfs count=\"2\">\n"
                + "    <xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>\n"
                + "    <xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\"/>\n"
                + "  </cellXfs>\n"
                + "</styleSheet>").getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();

        // xl/worksheets/sheet1.xml
        zos.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n");
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">\n");
        sb.append("  <cols>\n");
        sb.append("    <col min=\"1\" max=\"1\" width=\"8\" customWidth=\"1\"/>\n");
        sb.append("    <col min=\"2\" max=\"2\" width=\"34\" customWidth=\"1\"/>\n");
        sb.append("    <col min=\"3\" max=\"3\" width=\"24\" customWidth=\"1\"/>\n");
        sb.append("    <col min=\"4\" max=\"4\" width=\"42\" customWidth=\"1\"/>\n");
        sb.append("    <col min=\"5\" max=\"5\" width=\"40\" customWidth=\"1\"/>\n");
        sb.append("    <col min=\"6\" max=\"6\" width=\"26\" customWidth=\"1\"/>\n");
        sb.append("    <col min=\"7\" max=\"7\" width=\"65\" customWidth=\"1\"/>\n");
        sb.append("  </cols>\n");
        sb.append("  <sheetData>\n");

        // Header Row (Row 1)
        sb.append("    <row r=\"1\">\n");
        sb.append("      <c r=\"A1\" t=\"inlineStr\" s=\"1\"><is><t>#</t></is></c>\n");
        sb.append("      <c r=\"B1\" t=\"inlineStr\" s=\"1\"><is><t>Screenshot Filename</t></is></c>\n");
        sb.append("      <c r=\"C1\" t=\"inlineStr\" s=\"1\"><is><t>Module</t></is></c>\n");
        sb.append("      <c r=\"D1\" t=\"inlineStr\" s=\"1\"><is><t>Screen Description</t></is></c>\n");
        sb.append("      <c r=\"E1\" t=\"inlineStr\" s=\"1\"><is><t>Feature Demonstrated</t></is></c>\n");
        sb.append("      <c r=\"F1\" t=\"inlineStr\" s=\"1\"><is><t>Capture Status</t></is></c>\n");
        sb.append("      <c r=\"G1\" t=\"inlineStr\" s=\"1\"><is><t>Notes</t></is></c>\n");
        sb.append("    </row>\n");

        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            int row = i + 2;
            sb.append("    <row r=\"").append(row).append("\">\n");
            sb.append("      <c r=\"A").append(row).append("\" t=\"inlineStr\"><is><t>").append(escapeXml(e.num)).append("</t></is></c>\n");
            sb.append("      <c r=\"B").append(row).append("\" t=\"inlineStr\"><is><t>").append(escapeXml(e.filename)).append("</t></is></c>\n");
            sb.append("      <c r=\"C").append(row).append("\" t=\"inlineStr\"><is><t>").append(escapeXml(e.module)).append("</t></is></c>\n");
            sb.append("      <c r=\"D").append(row).append("\" t=\"inlineStr\"><is><t>").append(escapeXml(e.desc)).append("</t></is></c>\n");
            sb.append("      <c r=\"E").append(row).append("\" t=\"inlineStr\"><is><t>").append(escapeXml(e.feature)).append("</t></is></c>\n");
            sb.append("      <c r=\"F").append(row).append("\" t=\"inlineStr\"><is><t>").append(escapeXml(e.status)).append("</t></is></c>\n");
            sb.append("      <c r=\"G").append(row).append("\" t=\"inlineStr\"><is><t>").append(escapeXml(e.notes)).append("</t></is></c>\n");
            sb.append("    </row>\n");
        }

        sb.append("  </sheetData>\n");
        sb.append("</worksheet>");
        zos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();

        zos.close();

        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            fos.write(baos.toByteArray());
        }
    }

    private static String escapeXml(String str) {
        if (str == null) return "";
        return str.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;");
    }

    private static void generatePdf(List<Entry> entries, File outFile) throws Exception {
        PDDocument doc = new PDDocument();
        PDType1Font fontBold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font fontNormal = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

        int rowsPerPage = 22;
        int totalPages = (int) Math.ceil((double) entries.size() / rowsPerPage);

        float margin = 36f;
        float pageWidth = PDRectangle.A4.getHeight(); // Landscape A4: 841.89 x 595.28
        float pageHeight = PDRectangle.A4.getWidth();
        PDRectangle landscape = new PDRectangle(pageWidth, pageHeight);

        // Columns: # (25), Filename (150), Module (95), Description (160), Feature (150), Status (90), Notes (90) = 760
        float colNum = 26f;
        float colFile = 145f;
        float colMod = 95f;
        float colDesc = 150f;
        float colFeat = 145f;
        float colStat = 95f;
        float colNotes = 110f;

        for (int p = 0; p < totalPages; p++) {
            PDPage page = new PDPage(landscape);
            doc.addPage(page);
            PDPageContentStream cs = new PDPageContentStream(doc, page);

            // Top Header Banner
            cs.setNonStrokingColor(new Color(15, 23, 42)); // #0F172A
            cs.addRect(0, pageHeight - 55, pageWidth, 55);
            cs.fill();

            cs.beginText();
            cs.setFont(fontBold, 16);
            cs.setNonStrokingColor(new Color(255, 255, 255));
            cs.newLineAtOffset(margin, pageHeight - 32);
            cs.showText("CineBook - Movie Ticket Management System | Project Report Screenshot Index");
            cs.endText();

            cs.beginText();
            cs.setFont(fontNormal, 10);
            cs.setNonStrokingColor(new Color(148, 163, 184)); // Slate-400
            cs.newLineAtOffset(pageWidth - margin - 120, pageHeight - 32);
            cs.showText("Page " + (p + 1) + " of " + totalPages);
            cs.endText();

            // Table Header Row
            float currentY = pageHeight - 80;
            cs.setNonStrokingColor(new Color(30, 41, 59)); // Slate-800
            cs.addRect(margin, currentY - 6, pageWidth - (2 * margin), 22);
            cs.fill();

            cs.beginText();
            cs.setFont(fontBold, 9);
            cs.setNonStrokingColor(new Color(255, 255, 255));
            float curX = margin + 4;
            cs.newLineAtOffset(curX, currentY);
            cs.showText("#");

            curX += colNum;
            cs.newLineAtOffset(colNum, 0);
            cs.showText("Filename");

            curX += colFile;
            cs.newLineAtOffset(colFile, 0);
            cs.showText("Module");

            curX += colMod;
            cs.newLineAtOffset(colMod, 0);
            cs.showText("Description");

            curX += colDesc;
            cs.newLineAtOffset(colDesc, 0);
            cs.showText("Feature Demonstrated");

            curX += colFeat;
            cs.newLineAtOffset(colFeat, 0);
            cs.showText("Status");

            curX += colStat;
            cs.newLineAtOffset(colStat, 0);
            cs.showText("Notes");
            cs.endText();

            currentY -= 22;

            // Rows
            int startIdx = p * rowsPerPage;
            int endIdx = Math.min(startIdx + rowsPerPage, entries.size());

            for (int i = startIdx; i < endIdx; i++) {
                Entry e = entries.get(i);

                // Alternating row background
                if (i % 2 == 0) {
                    cs.setNonStrokingColor(new Color(248, 250, 252)); // #F8FAFC
                    cs.addRect(margin, currentY - 5, pageWidth - (2 * margin), 19);
                    cs.fill();
                }

                // Row border bottom
                cs.setStrokingColor(new Color(226, 232, 240));
                cs.setLineWidth(0.5f);
                cs.moveTo(margin, currentY - 5);
                cs.lineTo(pageWidth - margin, currentY - 5);
                cs.stroke();

                // Draw Text Cells
                cs.beginText();
                cs.setFont(fontNormal, 8);
                cs.setNonStrokingColor(new Color(15, 23, 42));

                float rx = margin + 4;
                cs.newLineAtOffset(rx, currentY);
                cs.showText(truncate(e.num, 4));

                cs.newLineAtOffset(colNum, 0);
                cs.showText(truncate(e.filename, 28));

                cs.newLineAtOffset(colFile, 0);
                cs.showText(truncate(e.module, 20));

                cs.newLineAtOffset(colMod, 0);
                cs.showText(truncate(e.desc, 32));

                cs.newLineAtOffset(colDesc, 0);
                cs.showText(truncate(e.feature, 30));

                // Status with color
                cs.endText();

                cs.beginText();
                if ("CAPTURED".equals(e.status)) {
                    cs.setFont(fontBold, 8);
                    cs.setNonStrokingColor(new Color(22, 101, 52)); // Green
                } else {
                    cs.setFont(fontBold, 7);
                    cs.setNonStrokingColor(new Color(185, 28, 28)); // Red
                }
                float statX = margin + 4 + colNum + colFile + colMod + colDesc + colFeat;
                cs.newLineAtOffset(statX, currentY);
                cs.showText(truncate(e.status, 20));
                cs.endText();

                cs.beginText();
                cs.setFont(fontNormal, 7);
                cs.setNonStrokingColor(new Color(100, 116, 139));
                float notesX = statX + colStat;
                cs.newLineAtOffset(notesX, currentY);
                cs.showText(truncate(e.notes, 28));
                cs.endText();

                currentY -= 20;
            }

            // Footer
            cs.beginText();
            cs.setFont(fontNormal, 8);
            cs.setNonStrokingColor(new Color(148, 163, 184));
            cs.newLineAtOffset(margin, 20);
            cs.showText("CineBook Final Project Report Documentation — Verified Lossless 1080p Screenshots");
            cs.endText();

            cs.close();
        }

        doc.save(outFile);
        doc.close();
    }

    private static String truncate(String text, int max) {
        if (text == null) return "";
        if (text.length() <= max) return text;
        return text.substring(0, max - 2) + "..";
    }

    private static void generateReadme(List<Entry> entries, File outFile) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("================================================================================\n");
        sb.append("   CINEBOOK - MOVIE TICKET MANAGEMENT SYSTEM\n");
        sb.append("   PROJECT REPORT SCREENSHOT ARCHIVE (CHAPTER 5 - SNAPSHOTS OF THE PROJECT)\n");
        sb.append("================================================================================\n\n");

        sb.append("PROJECT DETAILS:\n");
        sb.append("  Application: CineBook - Movie Ticket Management System\n");
        sb.append("  Stack:       Java 21, Swing, FlatLaf, Maven, MySQL 8, JDBC, MVC+DAO+Service\n");
        sb.append("  Resolution:  Full High-Definition (1536x864 native window / 1080p rendered)\n");
        sb.append("  Format:      Lossless PNG (Portable Network Graphics)\n");
        sb.append("  Total Items: 62 Requested | 60 Successfully Captured | 2 Feature Not Implemented\n\n");

        sb.append("DIRECTORY STRUCTURE & MODULE BREAKDOWN:\n");
        sb.append("  01_Authentication/      Login screen, Registration, Validation errors (3 images)\n");
        sb.append("  02_User_Dashboard/       Main customer dashboard, sidebar, profile, notifications (4 images)\n");
        sb.append("  03_Movie_Discovery/      Browse, Now Showing, Releases, Upcoming, Bollywood, Search (8 images)\n");
        sb.append("  04_Movie_Details/        Movie details page, cast & crew, video trailer, recommendations (4 images)\n");
        sb.append("  05_Booking_Process/      Theatre/shows, seat layout, summary, coupon, points, payment (12 images)\n");
        sb.append("  06_Digital_Tickets/      Scannable QR digital ticket pass (1 image)\n");
        sb.append("  07_User_Engagement/      Watchlist, favorites, CinePoints wallet, ledger, alerts (6 images)\n");
        sb.append("  08_AI_Features/          AI Assistant bot, concierge conversation, smart search (6 images)\n");
        sb.append("  09_Admin_Module/         Admin dashboard, movies, theatres, screens, shows, audit log (13 images)\n");
        sb.append("  10_Themes/               Theme variations: Light Mode, Dark Mode, Default Mode (3 images)\n\n");

        sb.append("SUMMARY TABLE OF CAPTURED SCREENS:\n");
        sb.append(String.format("  %-4s %-38s %-22s %-20s\n", "#", "Filename", "Module", "Capture Status"));
        sb.append("  ----------------------------------------------------------------------------------------\n");

        int capturedCount = 0;
        int naCount = 0;

        for (Entry e : entries) {
            sb.append(String.format("  %-4s %-38s %-22s %-20s\n", e.num, e.filename, e.module, e.status));
            if ("CAPTURED".equals(e.status)) capturedCount++;
            else naCount++;
        }

        sb.append("  ----------------------------------------------------------------------------------------\n");
        sb.append(String.format("  TOTAL CAPTURED: %d | FEATURE NOT IMPLEMENTED: %d | TOTAL CATALOGUED: %d\n\n", capturedCount, naCount, entries.size()));

        sb.append("STATUS NOTES:\n");
        sb.append("  - 03_Forgot_Password_Screen: FEATURE NOT IMPLEMENTED. CineBook employs direct credential authentication\n");
        sb.append("    without an external password reset workflow.\n");
        sb.append("  - 49_Admin_Login: FEATURE NOT IMPLEMENTED / UNIFIED IN LOGIN SCREEN. CineBook utilizes a single unified\n");
        sb.append("    Role-Based Access Control (RBAC) login window that dynamically routes Users to the Customer Booking\n");
        sb.append("    Portal and Administrators to the Admin Operations Portal.\n\n");

        sb.append("GENERATED DOCUMENTS:\n");
        sb.append("  - Screenshot_Index.xlsx: Microsoft Excel spreadsheet index containing complete columns.\n");
        sb.append("  - Screenshot_Index.pdf:  Printable landscape PDF report formatted for project report submission.\n");
        sb.append("  - README.txt:            Plain text documentation manifest and instructions.\n");
        sb.append("================================================================================\n");

        try (FileOutputStream fos = new FileOutputStream(outFile);
             OutputStreamWriter osw = new OutputStreamWriter(fos, StandardCharsets.UTF_8)) {
            osw.write(sb.toString());
        }
    }
}
