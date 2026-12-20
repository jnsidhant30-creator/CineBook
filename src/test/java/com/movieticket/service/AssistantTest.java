package com.movieticket.service;

import com.movieticket.controller.AssistantController;
import com.movieticket.dao.AssistantDAO;
import com.movieticket.model.*;
import com.movieticket.util.UserSession;
import com.movieticket.view.MovieAssistantView;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import javax.swing.*;
import java.math.BigDecimal;
import java.net.http.HttpTimeoutException;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

class AssistantTest {
    private final UserSession session = UserSession.getInstance();
    private static Movie movie(int id, String title, String genre, String language, String rating) {
        return new Movie(id,title,genre,123,language,new BigDecimal(rating),java.sql.Date.valueOf("2010-01-01"));
    }

    private final AssistantDAO db = new AssistantDAO() {
        @Override public List<Movie> catalog() {
            assertFalse(SwingUtilities.isEventDispatchThread());
            return List.of(movie(11,"Inception","Action","en","8.5"), movie(12,"Two","Action","hi","7.1"),
                    movie(13,"Three","Comedy","Hindi","9.8"));
        }
        @Override public Wallet wallet(int user) { return new Wallet(user*100,25); }
        @Override public List<String> history(int user) { return List.of("owner-"+user); }
        @Override public List<Screening> screenings(boolean today) {
            return List.of(new Screening(11,"Venue",LocalDateTime.now().plusHours(1),7,new BigDecimal("290")));
        }
        @Override public List<Offer> coupons(int user) {
            Coupon c = new Coupon();
            c.setCode("FIXTURE"); c.setActive(true); c.setAllowCinepoints(true);
            c.setStartDate(LocalDateTime.now().minusDays(1)); c.setExpiryDate(LocalDateTime.now().plusDays(1));
            c.setMinBookingAmount(new BigDecimal("200")); c.setDiscountType("PERCENTAGE");
            c.setDiscountValue(BigDecimal.TEN); c.setPerUserLimit(1);
            return List.of(new Offer(c,user==2 ? 0 : 1));
        }
    };
    private AiConciergeService offline;
    private AiConciergeService service(String key, KieApiService.Transport transport) {
        return new AiConciergeService(db,new KieMovieAssistantService(new KieApiService(() -> key,transport)),
                new AssistantMetadata() {
                    @Override Details details(Movie movie, boolean hindi) { throw new AssertionError(); }
                    @Override Set<Integer> credits(String person,boolean director) { return Set.of(); }
                    @Override Set<Integer> generalAudience() { return Set.of(); }
                }, new com.movieticket.util.RecommendationService(new com.movieticket.dao.RecommendationDAO() {
                    @Override public RecommendationData.Catalog catalog() throws java.sql.SQLException { return new RecommendationData.Catalog(db.catalog(),Map.of()); }
                    @Override public RecommendationData.Profile profile(int id) { return RecommendationData.Profile.EMPTY; }
                    @Override public Set<Integer> available() { return Set.of(); }
                }, System::nanoTime));
    }

    @BeforeEach void start() {
        session.startSession(new User(2,"fixture",null,"USER"));
        offline = service(null, req -> { throw new AssertionError("no transport without a key"); });
    }
    @AfterEach void end() { session.clearSession(); }

    private AiConciergeService.Answer ask(String q) throws Exception { return offline.answer(q,List.of()); }

    @Test void providerReceivesOnlyOneBasedPositionsAndPublicAttributes() throws Exception {
        var choices = KieMovieAssistantService.anonymousChoices(db.catalog());
        assertEquals(3, choices.size());
        for (int i = 0; i < choices.size(); i++) {
            assertEquals(i + 1, choices.get(i).get("id").intValue());
            assertFalse(choices.get(i).has("title"));
            assertEquals(6, choices.get(i).size());
        }
        assertFalse(choices.toString().contains("Inception"));
    }

    @Test void validatedResponse() throws Exception {
        var online = service("fixture",req -> {
            assertEquals("/gpt-5-2/v1/chat/completions",req.uri().getPath());
            assertTrue(req.timeout().isPresent());
            return new KieApiService.Reply(200,"""
                    {"choices":[{"message":{"content": "[{\\"id\\":2,\\"highlight\\":\\"genre\\"},{\\"id\\":1,\\"highlight\\":\\"rating\\"}]"}}]}
                    """);
        });
        var reply = online.answer("Suggest an action movie",List.of());
        assertEquals(List.of(12,11),reply.context());
        assertFalse(reply.retry());
        assertTrue(reply.text().contains("8.5"));
    }
    @Test void wrappedProviderResponseStillRequiresValidChoices() throws Exception {
        String item = "[{\"id\":1,\"highlight\":\"rating\"}]";
        for (String wrapped : List.of("<answer>"+item+"</answer>", "<output>\n```json\n"+item+"\n```\n</output>",
                "<answer>"+item+"</other>", "<answer>"+item+"</answer> extra", "<answer>[]</answer>")) {
            var root = KieApiService.JSON.createObjectNode();
            root.putArray("choices").addObject().putObject("message").put("content",wrapped);
            var reply = service("fixture", r -> new KieApiService.Reply(200,root.toString()))
                    .answer("Suggest comedy",List.of());
            assertEquals(List.of(13),reply.context());
            assertEquals(!(wrapped.endsWith("</output>") || wrapped.equals("<answer>"+item+"</answer>")),reply.retry());
        }
    }
    @Test void missingKeyAndFollowUp() throws Exception {
        var first = ask("Suggest a good action movie.");
        assertTrue(first.text().contains("KIE_API_KEY"));
        assertEquals(List.of(11,12),first.context());
        var best = offline.answer("Which one has the highest rating?",first.context());
        assertEquals(List.of(11),best.context());
        assertTrue(offline.answer("Is it available today?",best.context()).text().contains("7 seats"));
    }
    @ParameterizedTest @ValueSource(ints={401,403,402,429,500})
    void httpFailure(int status) throws Exception {
        AtomicInteger calls = new AtomicInteger();
        var result = service("fixture",r -> {
            calls.incrementAndGet(); return new KieApiService.Reply(status,"private error");
        }).answer("Suggest action",List.of());
        assertTrue(result.retry());
        assertFalse(result.text().contains("private"));
        assertEquals(2,result.movies().size());
        assertEquals(status==500?2:1,calls.get());
    }
    @ParameterizedTest @ValueSource(strings={"","invalid","{}","{\"code\":401}",
            "{\"choices\":[{\"message\":{\"content\":\" \"}}]}",
            "{\"choices\":[{\"message\":{\"content\":\"[{\\\"id\\\":999,\\\"highlight\\\":\\\"rating\\\"}]\"}}]}"})
    void badReplies(String body) throws Exception {
        var result = service("fixture",r -> new KieApiService.Reply(200,body)).answer("Recommend comedy",List.of());
        assertTrue(result.retry());
        assertEquals(List.of(13),result.context());
    }
    @Test void timeout() throws Exception {
        assertTrue(service("fixture",r -> { throw new HttpTimeoutException("sensitive"); })
                .answer("Suggest movies",List.of()).text().contains("timed out"));
    }
    @Test void searchAndLanguage() throws Exception {
        assertEquals(List.of(11),ask("Find Inception").context());
        assertNotNull(ask("Inception ka trailer dikhao").trailer());
        assertEquals(List.of(13),ask("Mujhe koi comedy movie suggest karo").context());
        assertEquals(List.of(13),ask("कॉमेडी फिल्म दिखाओ").context());
        assertEquals(List.of(11),ask("Aaj kaun si movie available hai?").context());
        assertEquals(List.of(11),ask("Recommend a movie under ₹300").context());
        assertTrue(ask("Recommend a movie under ₹290").movies().isEmpty());
        assertEquals(List.of(13,12),ask("Hindi movies from 2010").context());
        assertEquals(List.of(13),ask("movies rated above 9").context());
        assertEquals(List.of(12),ask("similar to Inception").context());
    }
    @Test void newSearchDoesNotInheritPreviousMovie() throws Exception {
        assertEquals(List.of(11),offline.answer("Aaj kaun si movie available hai?", List.of(13)).context());
        assertEquals(List.of(13,12),ask("Which movies are available in Hindi?").context());
        assertTrue(ask("Which movies are available in Hindi?").text().contains("catalog titles only"));
        assertEquals(List.of(11),offline.answer("Recommend a movie under ₹300", List.of(13)).context());
        assertNull(AssistantQuery.parse("movies for 2010").amount());
    }
    @Test void accountAndIsolation() throws Exception {
        assertTrue(ask("Mere CinePoints kitne hain?").text().contains("200"));
        assertTrue(ask("मेरे सिनेपॉइंट्स कितने हैं").text().contains("उपलब्ध"));
        assertTrue(ask("CinePoints on ₹80").text().contains("→ ₹80"));
        assertTrue(ask("My bookings user 3").text().contains("owner-2"));
        session.startSession(new User(3,"other",null,"USER"));
        assertThrows(CancellationException.class, () -> ask("my wallet"));
        assertTrue(service(null,null).answer("wallet",List.of()).text().contains("300"));
        assertFalse(service(null,null).answer("coupon",List.of()).text().contains("FIXTURE"));
    }
    @Test void couponAndBooking() throws Exception {
        assertTrue(ask("Koi active coupon available hai?").text().contains("FIXTURE"));
        assertTrue(ask("coupon for ₹120").text().contains("below minimum"));
        assertTrue(ask("coupon for ₹300 with points").text().contains("save ₹30.00"));
        assertTrue(ask("How to book a ticket?").text().contains("Book Tickets"));
        assertTrue(ask("How can I cancel my booking?").text().contains("Cancel Booking"));
        assertTrue(ask("QR ticket").text().contains("View Digital Receipt"));
    }
    @Test void onlyVerifiedMetadataIsUsed() throws Exception {
        var source = new AssistantMetadata() {
            @Override com.fasterxml.jackson.databind.JsonNode fetch(String path, String params) throws java.io.IOException {
                return KieApiService.JSON.readTree(switch (path) {
                    case "/search/person" -> """
                            {"results":[{"id":2,"name":"Test Name"}]}
                            """;
                    case "/person/2/movie_credits" -> """
                            {"crew":[{"id":9,"job":"Director"},{"id":10,"job":"Writer"}],"cast":[{"id":12}]}
                            """;
                    case "/discover/movie" -> {
                        assertTrue(params.contains("certification=G"));
                        yield """
                                {"results":[{"id":9}]}
                                """;
                    }
                    case "/movie/9" -> """
                            {"id":9,"overview":"An overview","credits":{"cast":[{"name":"A"}],
                            "crew":[{"job":"Director","name":"B"}]},"videos":{"results":[
                            {"type":"Trailer","site":"YouTube","official":false,"key":"12345678901"},
                            {"type":"Trailer","site":"YouTube","official":true,"key":"malicious?url"}]}}
                            """;
                    default -> throw new AssertionError(path);
                });
            }
        };
        assertEquals(Set.of(9),source.credits("test name",true));
        assertEquals(Set.of(12),source.credits("test name",false));
        assertEquals(Set.of(9),source.generalAudience());
        Movie movie = db.catalog().getFirst();
        movie.setTmdbId(9);
        var result = source.details(movie,false);
        assertEquals("An overview",result.overview());
        assertEquals("B",result.director());
        assertEquals("A",result.cast());
        assertNull(result.trailer());
    }

    @Test void networkFailureAndDatabaseFailureAreDistinct() throws Exception {
        var down = service("fixture", req -> { throw new java.net.ConnectException("private detail"); });
        var response = down.answer("Suggest an action movie",List.of());
        assertEquals(List.of(11,12),response.context());
        assertFalse(response.text().contains("private detail"));
        var missing = new AiConciergeService(new AssistantDAO() {
            @Override public Wallet wallet(int id) throws java.sql.SQLException { throw new java.sql.SQLException(); }
        },new KieMovieAssistantService(),new AssistantMetadata(),com.movieticket.util.RecommendationService.SHARED);
        var balance = missing.answer("my points",List.of());
        assertTrue(balance.retry());
        assertFalse(balance.text().contains("0"));
    }

    @Test void weekendAndDemand() {
        Show show = new Show(1,11,1,LocalDate.of(2026,12,19),LocalTime.NOON,new BigDecimal("200"));
        Seat premium = new Seat(1,1,"C1","AVAILABLE");
        assertEquals(new BigDecimal("330.00"),TicketPricing.price(premium,show,10,9));
    }
    @Test void concurrentQueriesHaveIndependentContext() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> offline.answer("highest rating",List.of(11,12)));
            var b = pool.submit(() -> offline.answer("highest rating",List.of(13)));
            assertEquals(List.of(11),a.get().context());
            assertEquals(List.of(13),b.get().context());
        }
    }
    @Nested
    class SwingCancellation {
        private MovieAssistantView view;
        private AssistantController controller;
        private final CountDownLatch started = new CountDownLatch(1);
        private final CountDownLatch interrupted = new CountDownLatch(1);
        private final CountDownLatch release = new CountDownLatch(1);
        private final AtomicInteger calls = new AtomicInteger();

        // Cold AWT, Windows font enumeration and icon initialization belong to fixture setup.
        @BeforeEach void createView() throws Exception {
            var slow = service("fixture", request -> {
                calls.incrementAndGet();
                started.countDown();
                try {
                    release.await();
                } catch (InterruptedException cancelled) {
                    interrupted.countDown();
                    // Simulate a late provider return even though the user cancelled.
                }
                return new KieApiService.Reply(403,"");
            });
            SwingUtilities.invokeAndWait(() -> {
                view = new MovieAssistantView();
                controller = new AssistantController(view,slow);
            });
        }

        @AfterEach void disposeView() throws Exception {
            release.countDown();
            SwingUtilities.invokeAndWait(() -> { if (controller!=null) controller.close(); });
        }

        @Test @Timeout(10) void edtAcceptsClearAndRejectsStaleResponse() throws Exception {
            SwingUtilities.invokeAndWait(() -> {
                view.getInputField().setText("Suggest movies");
                view.getInputField().postActionEvent();
                view.getInputField().setText("Suggest action");
                view.getInputField().postActionEvent();
            });
            assertTrue(started.await(3,TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(() -> view.getClearButton().doClick(0));
            assertTrue(interrupted.await(2,TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(view.getAskButton().isEnabled());
                assertTrue(view.getStatus().contains("ready"));
                assertEquals(1,calls.get());
            });
        }
    }
}
