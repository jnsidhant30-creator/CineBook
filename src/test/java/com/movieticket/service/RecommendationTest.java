package com.movieticket.service;

import com.movieticket.dao.*;
import com.movieticket.model.*;
import com.movieticket.model.RecommendationData.*;
import com.movieticket.service.RecommendationScoringService.Weights;
import com.movieticket.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

class RecommendationTest {
    final LocalDate today=LocalDate.of(2026,12,19);
    final Movie action=movie(7,"Night Run","Action, Thriller","hi",8);
    final Movie comedy=movie(2,"One Day","Comedy","en",8);
    final Movie seed=movie(8,"The Chase","Action","Hindi",7);
    final Catalog catalog=new Catalog(List.of(comedy,action),Map.of());
    final RecommendationScoringService scoring=new RecommendationScoringService(new Weights(25,20,15,10,10,10,5,5));
    final UserSession session=UserSession.getInstance();
    final AtomicLong time=new AtomicLong();
    final Fixture db=new Fixture();
    final RecommendationService service=new RecommendationService(db,time::get);
    User owner;

    class Fixture extends RecommendationDAO {
        AtomicInteger reads=new AtomicInteger(), profiles=new AtomicInteger();
        Profile current=Profile.EMPTY;
        Set<Integer> live=Set.of();
        boolean down;
        CountDownLatch entered, resume;
        @Override public Catalog catalog() throws SQLException {
            reads.incrementAndGet();
            if (down) throw new SQLException();
            return catalog;
        }
        @Override public Profile profile(int id) {
            profiles.incrementAndGet();
            if (entered!=null) {
                entered.countDown();
                try { assertTrue(resume.await(5,TimeUnit.SECONDS)); }
                catch (InterruptedException e) { throw new CancellationException(); }
            }
            return id==1 ? current : new Profile("comedy",null,List.of());
        }
        @Override public Set<Integer> available() throws SQLException {
            if (down) throw new SQLException();
            return live;
        }
    }
    @BeforeEach void start() {
        session.startSession(new User(1,"fixture",null,"USER"));
        owner=session.getCurrentUser();
    }
    @AfterEach void end() { session.clearSession(); }
    Movie movie(int id,String title,String genre,String language,int rating) {
        return new Movie(id,title,genre,100,language,BigDecimal.valueOf(rating),java.sql.Date.valueOf("2020-01-01"));
    }
    Profile signal(Kind kind) { return new Profile(null,null,List.of(new Signal(seed,kind,today))); }
    List<RecommendedMovie> rank(Profile profile) {
        return scoring.rank(catalog,profile,Set.of(),Category.FOR_YOU,null,today,true,10);
    }
    Page page() throws SQLException { return service.page(owner,Category.FOR_YOU,null); }
    @Test void coldStartPrioritizesLocalShows() {
        var result=scoring.rank(catalog,Profile.EMPTY,Set.of(7),Category.FOR_YOU,null,today,true,10);
        assertSame(action,result.getFirst().getMovie());
        assertTrue(result.getFirst().getReason().contains("show"));
    }
    @Test void explicitGenreIsTokenized() {
        var first=rank(new Profile("action, Drama",null,List.of())).getFirst();
        assertSame(action,first.getMovie());
        assertTrue(first.getReason().contains("action"));
    }
    @Test void languageCodesAndNamesAgree() {
        assertSame(action,rank(new Profile(null,"Hindi",List.of())).getFirst().getMovie());
    }
    @ParameterizedTest @EnumSource(value=Kind.class,names={"WATCHLIST","FAVORITE","BOOKED","VERIFIED"})
    void becauseYouLikedUsesRealSignals(Kind kind) {
        var result=scoring.rank(catalog,signal(kind),Set.of(),Category.LIKED,null,today,true,10);
        assertEquals(1,result.size());
        assertSame(action,result.getFirst().getMovie());
        assertTrue(result.getFirst().getReason().contains(switch(kind) {
            case VERIFIED -> "verified";
            case BOOKED -> "confirmed";
            case WATCHLIST -> "watchlist";
            default -> "favorite";
        }));
    }
    @Test void cancelledDoesNotSuppressOrInfluence() {
        var cancelled=new Profile(null,null,List.of(new Signal(comedy,Kind.CANCELLED,today)));
        assertEquals(2,rank(cancelled).size());
        assertEquals(rank(Profile.EMPTY).getFirst().getScore(),rank(cancelled).getFirst().getScore());
    }
    @Test void bookingExcludesBookedMovie() {
        var profile=new Profile(null,null,List.of(new Signal(comedy,Kind.BOOKED,today)));
        assertEquals(List.of(action),rank(profile).stream().map(RecommendedMovie::getMovie).toList());
    }
    @Test void latestInteractionHasMoreInfluence() {
        Movie older=movie(99,"Old","Comedy","English",8);
        var profile=new Profile(null,null,List.of(new Signal(older,Kind.FAVORITE,today.minusYears(2)),
                new Signal(seed,Kind.FAVORITE,today)));
        assertSame(action,rank(profile).getFirst().getMovie());
    }
    @Test void similarRequiresOverlapAndExcludesSelf() {
        assertEquals(List.of(action),new SimilarMoviesService().getSimilarMovies(seed,List.of(comedy,seed,action)));
    }
    @Test void cachedCreditsSupportMissingGenre() {
        seed.setTmdbId(910001); comedy.setTmdbId(910002);
        RecommendationScoringService.remember(910001,List.of("Test Person"),"");
        RecommendationScoringService.remember(910002,List.of("Test Person"),"");
        assertEquals(List.of(comedy),new SimilarMoviesService().getSimilarMovies(seed,List.of(comedy)));
    }
    @Test void trendingDistinguishesSources() {
        comedy.setTmdbPopularity(BigDecimal.TEN);
        var results=scoring.rank(new Catalog(catalog.movies(),Map.of(7,3)),Profile.EMPTY,Set.of(),Category.TRENDING,null,today,false,10);
        assertTrue(results.getFirst().getReason().contains("CineBook"));
        assertTrue(results.getLast().getReason().contains("TMDB"));
    }
    @Test void minimumVotesAndActualReleaseDates() {
        comedy.setTmdbVoteCount(4);
        action.setReleaseDate(java.sql.Date.valueOf(today.minusDays(4)));
        for (Category c:List.of(Category.TOP,Category.NEW))
            assertEquals(List.of(action),scoring.rank(catalog,Profile.EMPTY,Set.of(),c,null,today,false,10)
                    .stream().map(RecommendedMovie::getMovie).toList());
    }
    @Test void missingMetadataIsNotAFakeMatch() {
        Movie blank=new Movie(6,"Unknown",null,0,null,null);
        var result=scoring.rank(new Catalog(List.of(blank),Map.of()),signal(Kind.FAVORITE),Set.of(),Category.FOR_YOU,null,today,true,5);
        assertEquals(0,result.getFirst().getScore());
        assertFalse(result.getFirst().getReason().contains("popular"));
    }
    @Test void emptyCatalog() {
        assertTrue(scoring.rank(new Catalog(List.of(),Map.of()),Profile.EMPTY,Set.of(),Category.FOR_YOU,null,today,true,5).isEmpty());
    }
    @Test void stableIdTieBreak() {
        var reverse=new Catalog(List.of(action,comedy),Map.of());
        assertSame(comedy,scoring.rank(reverse,Profile.EMPTY,Set.of(),Category.FOR_YOU,null,today,true,5).getFirst().getMovie());
        assertSame(comedy,rank(Profile.EMPTY).getFirst().getMovie());
    }
    @Test void customWeightsAndNormalization() {
        var onlyGenre=new RecommendationScoringService(new Weights(1,0,0,0,0,0,0,0));
        var first=onlyGenre.rank(catalog,signal(Kind.WATCHLIST),Set.of(),Category.FOR_YOU,null,today,true,3).getFirst();
        assertSame(action,first.getMovie());
        assertEquals(1000,first.getScore());
        assertThrows(IllegalArgumentException.class,()->new Weights(0,0,0,0,0,0,0,0));
    }
    @Test void diversityBeforeRepeats() {
        Movie next=movie(9,"Night Run 2","Action","hi",9);
        var result=scoring.rank(new Catalog(List.of(action,comedy,next),Map.of()),signal(Kind.FAVORITE),Set.of(),
                Category.FOR_YOU,null,today,true,2);
        assertSame(comedy,result.getLast().getMovie());
    }
    @Test void exploreOutsideFamiliarGenres() throws Exception {
        db.current=signal(Kind.WATCHLIST);
        var result=service.page(owner,Category.EXPLORE,null);
        assertEquals(1,result.items().size());
        assertSame(comedy,result.items().getFirst().getMovie());
    }
    @Test void hitsExpiryAndRefresh() throws Exception {
        assertSame(page().items().getFirst(),page().items().getFirst());
        assertEquals(1,db.profiles.get());
        time.addAndGet(Duration.ofMinutes(16).toNanos());
        page();
        assertEquals(2,db.profiles.get());
        assertEquals(1,db.reads.get());
        time.addAndGet(Duration.ofMinutes(16).toNanos());
        page();
        assertEquals(2,db.reads.get());
        service.refresh();
        page();
        assertEquals(3,db.reads.get());
    }
    @Test void invalidationReactsToNewFavorite() throws Exception {
        assertSame(comedy,page().items().getFirst().getMovie());
        db.current=signal(Kind.FAVORITE);
        service.clearCache(1);
        assertSame(action,page().items().getFirst().getMovie());
    }
    @Test void liveAvailabilityAlwaysRechecked() throws Exception {
        db.live=Set.of(7);
        assertSame(action,service.page(owner,Category.AVAILABLE,null).items().getFirst().getMovie());
        db.live=Set.of();
        assertTrue(service.page(owner,Category.AVAILABLE,null).items().isEmpty());
    }
    @Test void offlineOnlyPublicCatalog() throws Exception {
        db.current=signal(Kind.FAVORITE);
        db.live=Set.of(7);
        page();
        db.down=true;
        var offline=page();
        assertTrue(offline.offline());
        assertEquals(Profile.EMPTY,offline.profile());
        assertTrue(offline.available().isEmpty());
        assertFalse(offline.items().isEmpty());
        assertTrue(service.page(owner,Category.AVAILABLE,null).items().isEmpty());
    }
    @Test void offlineWithoutSnapshot() {
        db.down=true;
        assertThrows(SQLException.class,this::page);
    }
    @Test void userIsolation() throws Exception {
        db.current=signal(Kind.FAVORITE);
        assertSame(action,page().items().getFirst().getMovie());
        session.startSession(new User(2,"second",null,"USER"));
        assertThrows(CancellationException.class,this::page);
        owner=session.getCurrentUser();
        assertSame(comedy,page().items().getFirst().getMovie());
    }
    @Test void concurrentRequestsCoalesce() throws Exception {
        try(var pool=Executors.newFixedThreadPool(4)) {
            var requests=pool.invokeAll(Collections.nCopies(10,(Callable<Page>)this::page));
            for (var r:requests) assertSame(comedy,r.get().items().getFirst().getMovie());
            assertEquals(1,db.reads.get());
            assertEquals(1,db.profiles.get());
        }
    }
    @Test void logoutDuringRefresh() throws Exception {
        db.entered=new CountDownLatch(1);
        db.resume=new CountDownLatch(1);
        try(var pool=Executors.newSingleThreadExecutor()) {
            var request=pool.submit(this::page);
            assertTrue(db.entered.await(3,TimeUnit.SECONDS));
            session.clearSession();
            db.resume.countDown();
            assertInstanceOf(CancellationException.class,assertThrows(ExecutionException.class,request::get).getCause());
        }
    }
    @Test void chatHistoryIsLocalAndMatchesDashboard() throws Exception {
        db.current=signal(Kind.BOOKED);
        var chat=new AiConciergeService(new AssistantDAO(){
            @Override public List<String> history(int id) { throw new AssertionError("must not return private history"); }
        },new KieMovieAssistantService(new KieApiService(()->"fixture",req->{throw new AssertionError();})),
                new AssistantMetadata(),service);
        for (String q:List.of("Suggest a movie for me","Recommend something based on my booking history",
                "Mujhe meri pasand ki movie suggest karo")) {
            assertEquals(page().items().getFirst().getMovie().getMovieId(),chat.answer(q,List.of()).context().getFirst());
        }
    }
    @Test void chatBudgetAndTodayUseFreeSeatsAndPriorIds() throws Exception {
        var chat=new AiConciergeService(new AssistantDAO(){
            @Override public List<Screening> screenings(boolean todayOnly) {
                return List.of(new Screening(2,"A",LocalDateTime.now(),0,BigDecimal.TEN),
                        new Screening(7,"B",LocalDateTime.now(),5,BigDecimal.valueOf(todayOnly ? 299 : 300)));
            }
        },new KieMovieAssistantService(),new AssistantMetadata(),service);
        assertTrue(chat.answer("Recommend movies under ₹300",List.of()).movies().isEmpty());
        assertTrue(chat.answer("Which recommended movies are available today?",List.of(2)).movies().isEmpty());
        assertEquals(List.of(7),chat.answer("Which recommended movies are available today?",List.of(7,2)).context());
    }
    @Test void offlineChatShowsOnlyPublicPicks() throws Exception {
        db.current=signal(Kind.FAVORITE);
        page();
        db.down=true;
        var chat=new AiConciergeService(new AssistantDAO(),new KieMovieAssistantService(),new AssistantMetadata(),service);
        var result=chat.answer("Suggest a movie for me",List.of());
        assertTrue(result.text().contains("cannot be confirmed"));
        assertFalse(result.movies().isEmpty());
        assertTrue(result.available().isEmpty());
        assertFalse(result.text().contains("your interest"));
    }

    private static java.util.stream.Stream<java.awt.Component> children(java.awt.Container c) {
        return Arrays.stream(c.getComponents()).flatMap(item -> item instanceof java.awt.Container child
                ? java.util.stream.Stream.concat(java.util.stream.Stream.of(child),children(child))
                : java.util.stream.Stream.of(item));
    }

    @Test void cardActionsRespectAvailabilityAndOfflineState() throws Exception {
        var clicks=new ArrayList<String>();
        var picks=rank(Profile.EMPTY);
        javax.swing.SwingUtilities.invokeAndWait(()->{
            var view=new com.movieticket.view.RecommendationView(null);
            view.bind(force -> clicks.add("refresh"+force),(m,a)->clicks.add(m.getMovieId()+" "+a.name()));
            view.showLoading();
            assertTrue(view.busy());
            view.display(new Page(picks,Set.of(7),Profile.EMPTY,false));
            var buttons=children(view).filter(javax.swing.JButton.class::isInstance)
                    .map(javax.swing.JButton.class::cast).toList();
            assertEquals(1,buttons.stream().filter(b->"Book Now".equals(b.getText())).count());
            buttons.stream().filter(b->b.getText()!=null && !b.getText().isBlank()).forEach(b->b.doClick(0));
            assertTrue(clicks.containsAll(List.of("refreshtrue","7 BOOK","7 DETAILS","7 FAVORITE","2 WATCHLIST")));
            view.display(new Page(picks,Set.of(),Profile.EMPTY,true));
            assertTrue(children(view).noneMatch(c->c instanceof javax.swing.JButton b &&
                    ("Book Now".equals(b.getText()) || "Favorite".equals(b.getText()))));
            view.failed();
            assertFalse(view.busy());
            view.close();
        });
    }

    @Test void cachedRankingCannotOutliveItsProfile() throws SQLException {
        db.current=signal(Kind.FAVORITE);
        service.page(owner,Category.LIKED,null);
        time.addAndGet(Duration.ofMinutes(14).toNanos());
        assertSame(action,page().items().getFirst().getMovie());
        db.current=new Profile("comedy",null,List.of());
        time.addAndGet(Duration.ofMinutes(2).toNanos());
        assertSame(comedy,page().items().getFirst().getMovie());
    }

    @Test void duplicateCatalogEntriesCollapseButDistinctRemakesRemain() {
        action.setTmdbId(99);
        action.setImdbId("tt1234567");
        Movie duplicate=movie(11,"Translated","Action","en",7);
        duplicate.setTmdbId(99);
        Movie imported=movie(12,"Imported","Action","hi",7);
        imported.setImdbId("tt1234567");
        Movie remake=movie(13,"Night Run","Action","hi",6);
        remake.setTmdbId(100);
        var data=new Catalog(List.of(imported,remake,duplicate,action),Map.of());
        var results=scoring.rank(data,Profile.EMPTY,Set.of(),Category.TOP,null,today,false,10);
        assertEquals(List.of(action,remake),results.stream().map(RecommendedMovie::getMovie).toList());
    }

    @Test void likedReasonUsesStrongerOfSavedAndConfirmedMatches() {
        Movie older=movie(32,"Old","Action","Hindi",8);
        var p=new Profile(null,null,List.of(new Signal(seed,Kind.BOOKED,today),
                new Signal(older,Kind.WATCHLIST,today.minusYears(2))));
        var result=scoring.rank(catalog,p,Set.of(),Category.LIKED,null,today,false,10);
        assertTrue(result.getFirst().getReason().contains("confirmed"));
    }
}
