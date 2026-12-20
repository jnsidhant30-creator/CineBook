package com.movieticket.util;

import com.movieticket.dao.RecommendationDAO;
import com.movieticket.model.*;
import com.movieticket.model.RecommendationData.*;
import com.movieticket.service.RecommendationScoringService;
import java.sql.SQLException;
import java.time.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.LongSupplier;
import java.util.concurrent.atomic.AtomicLong;

/** One local engine for the dashboard, movie details and chat. Call only on background workers. */
public final class RecommendationService {
    public static final RecommendationService SHARED = new RecommendationService(new RecommendationDAO(),System::nanoTime);
    private static final Duration PERSONAL = Duration.ofMinutes(15), PUBLIC = Duration.ofMinutes(30);
    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private final RecommendationDAO db;
    private final RecommendationScoringService scorer = new RecommendationScoringService(RecommendationScoringService.Weights.configured());
    // A list can be younger than the catalog/profile it used. Never serve it across input revisions.
    private final AtomicLong sequence = new AtomicLong();
    private final AtomicLong creditRevision = new AtomicLong();
    private record Snapshot<T>(long revision, T data) {}
    private record Key(User owner, Category category, int seed, LocalDate day, Set<Integer> available,
                       long catalogRevision, long profileRevision, long credits) {}
    private final RecommendationCache<Integer,Snapshot<Catalog>> catalogs;
    private final RecommendationCache<User,Snapshot<Profile>> profiles;
    private final RecommendationCache<Key,List<RecommendedMovie>> lists;
    private volatile Catalog lastCatalog;

    public RecommendationService(RecommendationDAO db, LongSupplier timer) {
        this.db=db;
        catalogs=new RecommendationCache<>(1,timer);
        profiles=new RecommendationCache<>(8,timer);
        lists=new RecommendationCache<>(48,timer);
    }

    public static void creditsChanged() { SHARED.creditRevision.incrementAndGet(); SHARED.lists.remove(k -> true); }
    public static void catalogChanged() { SHARED.refresh(); }
    public static void userChanged(int id) { SHARED.clearCache(id); }

    public void clearCache(int id) {
        profiles.remove(u -> u.getUserId()==id);
        lists.remove(k -> k.owner!=null && k.owner.getUserId()==id);
    }

    public void refresh() {
        catalogs.remove(k -> true);
        profiles.remove(u -> true);
        lists.remove(k -> true);
    }

    private static void require(User owner) {
        if (owner==null || owner.getUserId()<=0 || UserSession.getInstance().getCurrentUser()!=owner
                || Thread.currentThread().isInterrupted()) throw new CancellationException();
    }

    public Catalog catalog() throws SQLException { return snapshot().data(); }

    private Snapshot<Catalog> snapshot() throws SQLException {
        var current=catalogs.get(1,PUBLIC,()->new Snapshot<>(sequence.incrementAndGet(),db.catalog()));
        lastCatalog=current.data();
        return current;
    }

    private Snapshot<Profile> profile(User owner) throws SQLException {
        require(owner);
        var result=profiles.get(owner,PERSONAL,()->new Snapshot<>(sequence.incrementAndGet(),db.profile(owner.getUserId())));
        require(owner);
        return result;
    }

    private static boolean personal(Category c) {
        return switch(c) {
            case FOR_YOU, HISTORY, LIKED, EXPLORE, SOON, AVAILABLE -> true;
            default -> false;
        };
    }

    public Page page(User owner, Category category, Movie reference) throws SQLException {
        return db.batch(() -> loadPage(owner,category,reference));
    }

    private Page loadPage(User owner, Category category, Movie reference) throws SQLException {
        require(owner);
        LocalDate today=LocalDate.now(ZONE);
        try {
            var c=snapshot();
            Set<Integer> live=Set.copyOf(db.available());
            var p=profile(owner);
            boolean individual=personal(category);
            var key=new Key(individual ? owner : null,category,reference==null ? 0 : reference.getMovieId(),
                    today,individual ? live : Set.of(),c.revision(),individual ? p.revision() : 0,creditRevision.get());
            List<RecommendedMovie> items=lists.get(key,individual ? PERSONAL : PUBLIC,
                    () -> scorer.rank(c.data(),individual ? p.data() : Profile.EMPTY,live,category,reference,today,
                            diversify(category),category==Category.SIMILAR ? 6 : 12));
            require(owner);
            return new Page(items,live,p.data(),false);
        } catch (SQLException unavailable) {
            require(owner);
            Catalog snapshot=lastCatalog;
            if (snapshot==null) throw unavailable;
            // Never return private hints, saved states or availability when the database cannot be reached.
            Category safe=personal(category) && category!=Category.SOON ? Category.FOR_YOU : category;
            var items=category==Category.AVAILABLE ? List.<RecommendedMovie>of()
                    : scorer.rank(snapshot,Profile.EMPTY,Set.of(),safe,reference,today,diversify(safe),12);
            require(owner);
            return new Page(items,Set.of(),Profile.EMPTY,true);
        }
    }

    public Set<Integer> available(User owner) throws SQLException {
        require(owner);
        var result = db.available();
        require(owner);
        return result;
    }

    private static boolean diversify(Category category) {
        return category==Category.FOR_YOU || category==Category.EXPLORE || category==Category.LIKED;
    }

    /** Explicit chat filters are applied before selecting the shortlist. */
    public List<RecommendedMovie> filtered(User owner, List<Movie> candidates, Category category, Movie seed,
                                            boolean diverse) throws SQLException {
        require(owner);
        var data=new Catalog(candidates,catalog().localBookings());
        var p=personal(category) ? profile(owner).data() : Profile.EMPTY;
        var live=personal(category) ? db.available() : Set.<Integer>of();
        var result=scorer.rank(data,p,live,category,seed,LocalDate.now(ZONE),diverse,candidates.size());
        require(owner);
        return result;
    }
}
