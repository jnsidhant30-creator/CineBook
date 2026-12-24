package com.movieticket.service;

import com.movieticket.dao.*;
import com.movieticket.model.*;
import com.movieticket.model.RecommendationData.*;
import com.movieticket.util.DatabaseConnection;
import com.movieticket.util.RecommendationService;
import com.movieticket.util.UserSession;
import java.math.BigDecimal;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.parallel.Isolated;
import static org.junit.jupiter.api.Assertions.*;

/** Test JVM only. Every DAO, including the legacy static connection factory, uses the same private H2 database. */
@Isolated
class RecommendationDatabaseTest {
    private final RecommendationService engine=RecommendationService.SHARED;
    private final RecommendationDAO dao=new RecommendationDAO();
    private Connection fixture;
    private Properties config, previous;
    private User owner;

    @BeforeEach void setUp() throws Exception {
        String url="jdbc:h2:mem:cinema"+UUID.randomUUID()+";MODE=MySQL";
        fixture=DriverManager.getConnection(url,"","");
        var field=DatabaseConnection.class.getDeclaredField("properties");
        field.setAccessible(true);
        config=(Properties)field.get(null);
        previous=(Properties)config.clone();
        config.setProperty("db.url",url);
        config.setProperty("db.username","");
        config.setProperty("db.password","");
        try(var db=DatabaseConnection.getConnection()) {
            assertEquals(fixture.getMetaData().getURL(),db.getMetaData().getURL());
        }
        try(var s=fixture.createStatement()) {
            s.execute("""
                CREATE TABLE users(user_id INT PRIMARY KEY);
                CREATE TABLE movies(movie_id INT PRIMARY KEY,title VARCHAR,genre VARCHAR,language VARCHAR,
                   duration INT,rating DECIMAL(4,2),release_date DATE,tmdb_popularity DECIMAL);
                CREATE TABLE theatres(theatre_id INT PRIMARY KEY,theatre_name VARCHAR,city VARCHAR,status VARCHAR);
                CREATE TABLE shows(show_id INT PRIMARY KEY,movie_id INT,theatre_id INT,screen_id INT,show_date DATE,
                   show_time TIME,end_time TIME,ticket_price DECIMAL,premium_price DECIMAL,vip_price DECIMAL,status VARCHAR);
                CREATE TABLE seats(seat_id INT PRIMARY KEY,theatre_id INT,seat_number VARCHAR,status VARCHAR);
                CREATE TABLE seat_holds(show_id INT,seat_id INT,status VARCHAR,expires_at TIMESTAMP);
                CREATE TABLE bookings(booking_id INT AUTO_INCREMENT PRIMARY KEY,user_id INT,show_id INT,booking_date TIMESTAMP,
                   total_amount DECIMAL,status VARCHAR,is_verified BOOLEAN DEFAULT FALSE,verified_at TIMESTAMP);
                CREATE TABLE booking_details(booking_id INT,seat_id INT);
                CREATE TABLE refunds(booking_id INT,refund_reference VARCHAR,refund_amount DECIMAL,status VARCHAR,processed_at TIMESTAMP);
                CREATE TABLE notifications(user_id INT,title VARCHAR,message VARCHAR);
                CREATE TABLE cinepoints_transactions(booking_id INT,status VARCHAR);
                CREATE TABLE user_preferences(user_id INT PRIMARY KEY,preferred_languages VARCHAR,preferred_genres VARCHAR);
                CREATE TABLE recently_viewed(movie_id INT,user_id INT,viewed_at TIMESTAMP);
                INSERT INTO users VALUES(1),(2);
                INSERT INTO movies VALUES(1,'Seed','Action','hi',100,8,'2019-01-01',5),
                    (2,'Funny','Comedy','hi',100,8,'2019-01-01',5),(3,'Chase','Action','en',100,8,'2019-01-01',5);
                INSERT INTO theatres VALUES(1,'Fixture','City','ACTIVE');
                INSERT INTO shows VALUES(10,1,1,1,TIMESTAMPADD(DAY,1,CURRENT_DATE),'15:00',NULL,120,200,400,'ACTIVE'),
                    (11,2,1,1,TIMESTAMPADD(DAY,-1,CURRENT_DATE),'15:00',NULL,100,150,200,'ACTIVE');
                INSERT INTO seats VALUES(1,1,'A1','INACTIVE'),(2,1,'C1','AVAILABLE'),(3,1,'E1','AVAILABLE');
                """);
        }
        new FavoriteDAO();
        new WatchlistDAO();
        engine.refresh();
        UserSession.getInstance().startSession(new User(1,"fixture",null,"USER"));
        owner=UserSession.getInstance().getCurrentUser();
    }

    @AfterEach void close() throws SQLException {
        UserSession.getInstance().clearSession();
        engine.refresh();
        if(previous!=null) {
            config.clear();
            config.putAll(previous);
        }
        if(fixture!=null) fixture.close();
    }

    private Page page(Category category) throws SQLException {
        Page p=engine.page(owner,category,null);
        assertFalse(p.offline());
        return p;
    }

    @Test void savedChangesRefreshRealProfileAndRemainPrivate() throws SQLException {
        var favorites=new FavoriteDAO();
        var watchlist=new WatchlistDAO();
        assertTrue(page(Category.LIKED).items().isEmpty());
        assertTrue(favorites.addToFavorites(1,1));
        assertEquals(3,page(Category.LIKED).items().getFirst().getMovie().getMovieId());
        assertTrue(watchlist.addToWatchlist(1,2));
        assertTrue(page(Category.FOR_YOU).profile().contains(2,Kind.WATCHLIST));
        assertTrue(dao.profile(2).signals().isEmpty());
        assertTrue(favorites.removeFromFavorites(1,1));
        assertFalse(page(Category.FOR_YOU).profile().contains(1,Kind.FAVORITE));
        assertTrue(watchlist.removeFromWatchlist(1,2));
        assertTrue(page(Category.FOR_YOU).profile().signals().isEmpty());
    }

    @Test void bookingAndCancellationChangeHistoryPopularityAndInventory() throws SQLException {
        assertTrue(page(Category.HISTORY).profile().signals().isEmpty());
        int booking=new BookingDAO().createBooking(new Booking(0,1,10,LocalDateTime.now(),BigDecimal.TEN,"CONFIRMED"));
        assertTrue(booking>0);
        try (var stmt=fixture.prepareStatement("INSERT INTO booking_details VALUES(?,2),(?,3)")) {
            stmt.setInt(1,booking);
            stmt.setInt(2,booking);
            stmt.executeUpdate();
        }
        assertTrue(page(Category.HISTORY).profile().contains(1,Kind.BOOKED));
        assertFalse(page(Category.HISTORY).profile().contains(1,Kind.VERIFIED));
        assertTrue(page(Category.TRENDING).items().getFirst().getReason().contains("CineBook"));
        assertTrue(page(Category.AVAILABLE).items().isEmpty());
        assertTrue(new CancellationDAO().cancelBookingTransactionally(1,booking,BigDecimal.ONE));
        assertTrue(page(Category.HISTORY).profile().signals().isEmpty());
        assertEquals(Set.of(1),page(Category.AVAILABLE).available());
        assertTrue(page(Category.TRENDING).items().getFirst().getReason().contains("TMDB"));
    }

    @Test void changedPreferencesMovieAndScheduleInvalidatePages() throws SQLException {
        assertNull(page(Category.FOR_YOU).profile().genres());
        var pref=new UserPreference();
        pref.setUserId(1);
        pref.setPreferredGenres("Comedy");
        assertTrue(dao.saveUserPreference(pref));
        assertEquals(2,page(Category.FOR_YOU).items().getFirst().getMovie().getMovieId());
        var replacement=new Movie(2,"Revised","Comedy",99,"hi",BigDecimal.TEN);
        assertTrue(new MovieDAO().updateMovie(replacement));
        assertEquals("Revised",page(Category.FOR_YOU).items().getFirst().getMovie().getTitle());
        var show=dao.bookableShows(1).getFirst();
        assertEquals(10,show.getShowId());
        assertTrue(dao.bookableShows(2).isEmpty());
        show.setStatus("CANCELLED");
        assertTrue(new ShowDAO().updateShow(show));
        assertTrue(dao.bookableShows(1).isEmpty());
        assertTrue(page(Category.AVAILABLE).items().isEmpty());
    }

    @Test void budgetUsesActualUnheldSeatCategories() throws Exception {
        var chat=new AiConciergeService();
        var reply=chat.answer("Recommend movies under ₹300",List.of());
        assertEquals(List.of(1),reply.context());
        assertTrue(reply.text().contains("2 seats free"));
        try (var s=fixture.createStatement()) {
            s.execute("INSERT INTO seat_holds VALUES(10,2,'ACTIVE',TIMESTAMPADD(MINUTE,5,NOW()))");
            assertTrue(chat.answer("Recommend movies under ₹300",List.of()).movies().isEmpty());
            assertEquals(1,dao.bookableShows(1).size());
            s.execute("INSERT INTO seat_holds VALUES(10,3,'ACTIVE',TIMESTAMPADD(MINUTE,5,NOW()))");
            assertTrue(dao.bookableShows(1).isEmpty());
            assertTrue(page(Category.AVAILABLE).available().isEmpty());
        }
    }

    @Test void dashboardChatAndBookingExcludePastAndUnreleasedShows() throws Exception {
        var movies=new MovieDAO();
        var chat=new AssistantDAO();
        assertEquals(Set.of(1),movies.getMovieIdsWithShows());
        assertEquals(1,chat.screenings(false).size());
        try(var s=fixture.createStatement()) {
            s.execute("UPDATE movies SET release_date=TIMESTAMPADD(DAY,2,CURRENT_DATE) WHERE movie_id=1");
        }
        assertTrue(movies.getMovieIdsWithShows().isEmpty());
        assertTrue(dao.bookableShows(1).isEmpty());
        assertTrue(chat.screenings(false).isEmpty());
    }

    @Test void historyJoinsSeatsPaymentsAndRefundsOnlyForOwner() throws SQLException {
        try (var s=fixture.createStatement()) {
            s.execute("""
                CREATE TABLE payments(payment_id INT, booking_id INT, transaction_id VARCHAR, payment_method VARCHAR);
                INSERT INTO bookings(booking_id,user_id,show_id,booking_date,total_amount,status)
                    VALUES(4,1,10,NOW(),220,'CANCELLED'),(5,2,11,NOW(),100,'CONFIRMED');
                INSERT INTO booking_details VALUES(4,2),(4,3),(5,1);
                INSERT INTO payments VALUES(1,4,'fixture','card');
                INSERT INTO refunds VALUES(4,'fixture',220,'SUCCESS',NOW());
                """);
        }
        var data=new BookingDAO().history(1);
        assertEquals(1,data.size());
        var row=data.getFirst();
        assertEquals(List.of("C1","E1"),row.seats());
        assertEquals("Seed",row.title());
        assertEquals("card",row.method());
        assertEquals("SUCCESS",row.refund().getStatus());
    }
}
