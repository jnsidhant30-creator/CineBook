package com.movieticket.service;

import com.movieticket.dao.*;
import com.movieticket.model.*;
import com.movieticket.util.UserSession;
import com.movieticket.util.RecommendationService;
import com.movieticket.model.RecommendationData.*;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.stream.Collectors;
import static com.movieticket.service.AssistantQuery.Language.HI;

/** One session per dashboard. The EDT commits context only for a still-current result. */
public class AiConciergeService {
    public record Answer(String text, List<Movie> movies, String status, boolean retry, String trailer, Set<Integer> available) {
        public Answer { movies = List.copyOf(movies); available = Set.copyOf(available); }
        public Answer(String text, List<Movie> movies, String status, boolean retry, String trailer) {
            this(text,movies,status,retry,trailer,Set.of());
        }
        public List<Integer> context() { return movies.stream().map(Movie::getMovieId).toList(); }
    }

    private final User owner = UserSession.getInstance().getCurrentUser();
    private final RecommendationService engine;
    private final AssistantDAO db;
    private final KieMovieAssistantService ai;
    private final AssistantMetadata metadata;
    public AiConciergeService() {
        this(new AssistantDAO(), new KieMovieAssistantService(), new AssistantMetadata(), RecommendationService.SHARED);
    }
    AiConciergeService(AssistantDAO db, KieMovieAssistantService ai, AssistantMetadata metadata, RecommendationService engine) {
        this.engine = engine;
        this.db = db;
        this.ai = ai;
        this.metadata = metadata;
    }

    public boolean active() {
        return owner != null && owner.getUserId() > 0 && UserSession.getInstance().getCurrentUser() == owner;
    }

    public Answer answer(String raw, List<Integer> context) throws InterruptedException {
        if (!active() || Thread.currentThread().isInterrupted()) throw new CancellationException();
        if (raw.isBlank() || raw.length() > 500) return local("Enter a question of up to 500 characters.", List.of());
        var query = AssistantQuery.parse(raw);
        Answer result;
        try {
            String direct = new AssistantAccounts(db).answer(query, owner.getUserId());
            if (direct!=null) result=local(direct,List.of());
            else if (query.has("for me|meri pasand|मेरी पसंद|my booking history") && query.personalRequest()
                    && !query.shows() && query.genreWithoutHistory()==null && query.language()==null && query.amount()==null
                    && !query.has("similar|like|starring|directed|trailer|rating|family|watchlist|favorites")
                    && !query.text().matches(".*[0-9].*")) {
                var page=engine.page(owner,query.history() ? Category.HISTORY : Category.FOR_YOU,null);
                var picks=page.items().stream().limit(3).toList();
                String intro=page.offline() ? "Cached catalog only. Live availability cannot be confirmed."
                        : query.lang().say("Recommended for you","आपके लिए सुझाव","Aapke liye suggestions");
                if (!page.offline() && query.history() && page.profile().signals().stream()
                        .noneMatch(s -> s.kind()==Kind.BOOKED || s.kind()==Kind.VERIFIED))
                    intro=query.lang().say("No confirmed bookings yet. Here are catalog picks.",
                            "अभी कोई कन्फर्म बुकिंग नहीं है। सूची से सुझाव", "Abhi koi confirmed booking nahi hai. Catalog se suggestions");
                if (picks.isEmpty()) intro="No matching catalog movies yet.";
                String reasons=picks.stream().map(r -> r.getMovie().getTitle()+" • "+r.getReason()).collect(Collectors.joining("\n"));
                result=new Answer(intro+"\n"+reasons,picks.stream().map(RecommendedMovie::getMovie).toList(),
                        page.offline() ? "Database unavailable" : "CineBook • Local",page.offline(),null,page.available());
            } else {
                result=movies(query,context);
                if (!result.movies().isEmpty()) {
                    try {
                        result=new Answer(result.text(),result.movies(),result.status(),result.retry(),result.trailer(),engine.available(owner));
                    } catch (SQLException offline) {
                        result=new Answer(result.text()+"\nLive availability cannot be confirmed.",result.movies(),
                                "Database unavailable",true,result.trailer());
                    }
                }
            }
        } catch (SQLException e) {
            result = new Answer(query.lang().say("I couldn't check CineBook data. Please retry.",
                    "डेटा उपलब्ध नहीं है। फिर कोशिश करें।","Data nahi mila. Dobara try karein."), List.of(), "Database unavailable", true, null);
        } catch (IOException e) {
            result = new Answer(query.lang().say("I couldn't verify those credits or age classifications. Try a title or genre.",
                    "कलाकार या आयु वर्ग की पुष्टि नहीं हुई। नाम या शैली लिखें।","Credits ya age rating verify nahi hui. Title ya genre batayein."),
                    List.of(), "TMDB unavailable", true, null);
        }
        if (!active() || Thread.currentThread().isInterrupted()) throw new CancellationException();
        return result;
    }

    private Answer local(String text, List<Movie> movies) {
        return new Answer(text, movies, "CineBook • Local", false, null);
    }

    static BigDecimal rating(Movie m) {
        BigDecimal tmdb=m.getTmdbVoteAvg();
        if (tmdb!=null && tmdb.signum()>0 && tmdb.compareTo(BigDecimal.TEN)<=0) return tmdb;
        BigDecimal local=m.getRating();
        return local!=null && local.signum()>0 && local.compareTo(BigDecimal.TEN)<=0 ? local : null;
    }

    public static String summary(Movie m) {
        List<String> fields = new ArrayList<>();
        if (m.getGenre() != null) fields.add(m.getGenre());
        if (m.getLanguage() != null && !m.getLanguage().isBlank()) fields.add(MovieDAO.formatLanguage(m.getLanguage()));
        if (m.getDuration() > 0) fields.add(m.getDuration() + " min");
        if (m.getReleaseDate() != null) fields.add(m.getReleaseDate().toString());
        if (rating(m) != null) fields.add((rating(m) == m.getTmdbVoteAvg() ? "TMDB " : "Rating ") + rating(m) + "/10");
        return String.join("  •  ", fields);
    }

    private static final Set<String> COMMON_WORDS = Set.of("the","her","one","today","show","movie","action","comedy","love","hindi");
    private static final java.util.regex.Pattern PUNCTUATION = java.util.regex.Pattern.compile("[^\\p{L}\\p{M}\\d]+");

    private static String norm(String s) {
        return s == null ? "" : PUNCTUATION.matcher(s.toLowerCase(Locale.ROOT)).replaceAll(" ").strip();
    }

    private static boolean matchesGenre(Movie m, String genre) {
        if (genre==null) return true;
        String genres = norm(m.getGenre()).replace("sci fi", "science fiction");
        return genre == null || (" " + genres + " ").contains(" " + genre + " ");
    }

    private Answer movies(AssistantQuery q, List<Integer> context) throws SQLException, IOException, InterruptedException {
        var l = q.lang();
        var catalog = engine.catalog().movies();
        if (catalog.size() == 1200 && (q.has("similar|like") || !q.personal() && !q.has("suggest|recommend|trending"))) catalog = db.catalog();
        String words = norm(q.text());
        String genre = q.genreWithoutHistory();
        String language = q.language();
        boolean top = q.has("highest|best rated|top rated|सबसे अच्छी|सबसे ज्यादा|sabse");
        boolean similar = q.has("similar|जैसी|जैसा|jaisi|jaisa") || q.has("movies? like|films? like|something like");
        boolean trending = q.has("trending|popular|ट्रेंडिंग|लोकप्रिय");
        boolean family = q.has("family|children|kids|परिवार|बच्चों");
        boolean trailer = q.has("trailer|ट्रेलर");
        boolean info = q.has("plot|cast|overview|director|runtime|duration|release date|details|about|rating|कहानी|कलाकार|निर्देशक|रेटिंग");
        BigDecimal budget = q.amount();
        String year = q.group("\\b((?:19|20)\\d\\d)\\b");
        String score = q.group("(?:rating(?: of)?|rated|above|at least|रेटिंग)\\s*(?:above |over |of |>=? )?([0-9](?:\\.\\d+)?|10)\\b");
        if (score == null) score = q.group("\\b(\\d(?:\\.\\d+)?)(?:\\+|/10| से ऊपर)");
        boolean show = q.shows() || budget != null;
        boolean catalogLanguage = language != null && !q.today() && budget == null
                && q.has("available|उपलब्ध") && !q.has("shows?|showing|seats?|tickets?|cinemas?|theat(?:er|re)s?|शो|सीट|टिकट");
        String person = q.group("(?:directed by|starring|featuring|actor|films? (?:by|with)|movies? (?:by|with)|निर्देशक|अभिनेता) +([\\p{L}\\p{M} .'-]{2,70})");
        if (person == null) person = q.group("^([\\p{L}\\p{M} .'-]+) (?:की फिल्में|ki movies)$");
        if (person != null) {
            Set<Integer> ids = metadata.credits(person.strip().replaceFirst("[.]+$", ""), q.has("directed|by|निर्देशक"));
            catalog = catalog.stream().filter(m -> m.getTmdbId() != null && ids.contains(m.getTmdbId())).toList();
        }
        if (family) {
            var ids = metadata.generalAudience();
            catalog = catalog.stream().filter(m -> m.getTmdbId() != null && ids.contains(m.getTmdbId())).toList();
        }

        // Prefer the longest complete title, not short titles embedded in common questions.
        Movie named = catalog.stream().filter(m -> {
            String title = norm(m.getTitle());
            return title.equals(words) || title.length() >= 3 && !COMMON_WORDS.contains(title)
                    && (" " + words + " ").contains(" " + title + " ");
        }).max(Comparator.comparingInt(m -> m.getTitle().length())).orElse(null);
        boolean follow = !context.isEmpty() && named == null && ((top && genre == null && language == null) || q.has("it|its|that|these|them|one|those|first|second|third|उसकी|इसकी|यह|इसका|इसमें|iski|iska|inme|ye")
                || (genre == null && language == null && (trailer || similar || info || show) && !q.has("movies?|films?|फिल्में|फिल्म|फ़िल्में|मूवीज|मूवी|kaun|कौन") && budget == null));
        List<Integer> previous = context.stream().limit(4).toList();
        if (follow && !top) {
            int pos = q.has("second") ? 1 : q.has("third") ? 2 : 0;
            if (pos < previous.size()) named = catalog.stream().filter(m -> m.getMovieId() == previous.get(pos)).findFirst().orElse(null);
        }
        if (named != null && !similar) {
            if (show && !trailer) return screenings(q, List.of(named), budget);
            return details(q, named, trailer, info);
        }
        if (similar && named == null)
            return local(l.say("Which movie should I match?", "किस फ़िल्म जैसी?", "Kis movie jaisi?"), List.of());

        final Movie reference = named;
        final String filter = similar ? null : genre;
        final BigDecimal min = score == null ? null : new BigDecimal(score);
        final boolean onlyPrevious = follow && top || q.has("recommended") && !previous.isEmpty();
        Comparator<Movie> order = Comparator.comparing(AiConciergeService::rating, Comparator.nullsLast(Comparator.reverseOrder()));

        var matches = catalog.stream()
                .filter(m -> !onlyPrevious || previous.contains(m.getMovieId()))
                .filter(m -> reference == null || m.getMovieId() != reference.getMovieId())
                .filter(m -> !top || rating(m) != null)
                .filter(m -> matchesGenre(m, filter))
                .filter(m -> language == null || m.getLanguage()!=null && language.equalsIgnoreCase(MovieDAO.formatLanguage(m.getLanguage())))
                .filter(m -> year == null || m.getReleaseDate()!=null && m.getReleaseDate().toString().startsWith(year))
                .filter(m -> min == null || rating(m)!=null && rating(m).compareTo(min)>=0)
                .sorted(order).toList();

        boolean recommend = q.has("suggest|recommend|recommended|recommendations?|suggestions?|good|best|something|बताना|सुझाओ|बताओ|अच्छी|दिखाओ|batao|dikhao");
        if (filter == null && language == null && year == null && min == null && !family && person == null
                && !top && !similar && !trending && !show && !recommend && !q.personal() && !q.has("movies|films|फिल्में|फ़िल्में")) {
            String key = words.replaceFirst("^(search for|search|find|movie|about|tell me about|trailer of|trailer for) ", "");
            matches = matches.stream().filter(m -> !key.isBlank() && norm(m.getTitle()).contains(key)).toList();
        }
        List<RecommendedMovie> ranked = List.of();
        boolean personal = q.personal() || q.has("for me|my taste|meri pasand|मेरी पसंद|recommended");
        if ((recommend || similar || trending || personal) && !top) {
            Category category = similar ? Category.SIMILAR : trending ? Category.TRENDING
                    : q.history() ? Category.HISTORY : q.has("watch ?list|favou?rites?") ? Category.LIKED : Category.FOR_YOU;
            ranked = engine.filtered(owner,matches,category,reference,genre==null && category==Category.FOR_YOU);
            matches = ranked.stream().map(RecommendedMovie::getMovie).toList();
        }
        if (matches.isEmpty()) return local(l.say("No verified match. Try a movie title, genre, language or year.",
                "मेल नहीं मिला। फ़िल्म, शैली, भाषा या साल लिखें।","Match nahi mila. Title, genre, language ya year batayein."), List.of());
        if (show) {
            Answer times = screenings(q, matches, budget);
            if (catalogLanguage && times.movies().isEmpty()) {
                return local(times.text() + l.say(" These are catalog titles only.",
                        " ये केवल सूची में हैं।", " Ye sirf catalog mein hain."), matches.stream().limit(3).toList());
            }
            return times;
        }
        if (top) return local(l.say("Highest rated","सबसे अधिक रेटिंग","Sabse zyada rating") + " • " + matches.getFirst().getTitle()
                + "  " + rating(matches.getFirst()) + "/10", List.of(matches.getFirst()));
        String intro = trending ? l.say("Trending movies", "लोकप्रिय फ़िल्में", "Trending movies")
                : family ? "TMDB • US certification G"
                : l.say("From the CineBook catalog","CineBook की फ़िल्में","CineBook se aapke liye");
        var shortlist = matches.stream().limit(3).toList();
        String explanations = ranked.stream().limit(3).map(r -> r.getMovie().getTitle()+" • "+r.getReason())
                .collect(Collectors.joining("\n"));
        if (!explanations.isEmpty()) intro += "\n" + explanations;
        if (!recommend || trending || family || similar || personal) return local(intro, shortlist);
        try {
            var candidates = shortlist;
            // Never send raw chat, identity, balances or booking data.
            String preference = String.join(" ", Objects.toString(filter,""), Objects.toString(language,""),
                    Objects.toString(year,""), q.has("short|quick") ? "short" : "highly rated", similar ? "similar genre" : "");
            var picks = ai.recommend(candidates, preference);
            List<Movie> selected = new ArrayList<>();
            List<String> reasons = new ArrayList<>();
            for (var pick : picks) {
                Movie m = candidates.stream().filter(item -> item.getMovieId()==pick.id()).findFirst().orElseThrow();
                selected.add(m);
                String highlight = switch (pick.highlight()) {
                    case "rating" -> rating(m) != null ? rating(m) + "/10" : null;
                    case "language" -> m.getLanguage() != null ? MovieDAO.formatLanguage(m.getLanguage()) : null;
                    case "runtime" -> m.getDuration() > 0 ? m.getDuration() + " min" : null;
                    default -> m.getGenre();
                };
                String reason=ranked.stream().filter(r->r.getMovie().getMovieId()==m.getMovieId())
                        .map(RecommendedMovie::getReason).findFirst().orElse("");
                reasons.add(m.getTitle() + (highlight == null || reason.contains(highlight) ? "" : " • " + highlight)
                        + (reason.isBlank() ? "" : " • " + reason));
            }
            return new Answer(String.join("\n", reasons), selected, "Kie • Online", false, null);
        } catch (KieApiService.Failure e) {
            return new Answer(intro + "\n" + e.getMessage(), shortlist, "CineBook • Local fallback", true, null);
        }
    }

    private Answer details(AssistantQuery q, Movie m, boolean trailer, boolean info) {
        var l = q.lang();
        String text = m.getTitle() + "\n" + summary(m);
        String key = AssistantMetadata.localTrailer(m);
        boolean offline = false;
        if (m.getTmdbId() != null && (info || trailer && key == null)) {
            try {
                var extra = metadata.details(m, l == HI);
                if (extra.trailer() != null) key = extra.trailer();
                if (!extra.overview().isBlank()) text += "\n" + extra.overview();
                if (!extra.director().isBlank()) text += l.say("\nDirector • ","\nनिर्देशक • ","\nDirector • ") + extra.director();
                if (!extra.cast().isBlank()) text += l.say("\nCast • ","\nकलाकार • ","\nCast • ") + extra.cast();
            } catch (IOException e) {
                offline = true;
                text += l.say("\nTMDB details unavailable.","\nTMDB विवरण उपलब्ध नहीं हैं।","\nTMDB details nahi mile.");
            }
        }
        if (trailer) text += key == null ? l.say("\nNo verified trailer. Watch Trailer offers a search.",
                "\nट्रेलर सत्यापित नहीं है। Watch Trailer से खोजें।","\nVerified trailer nahi mila. Watch Trailer se search karein.")
                : l.say("\nOfficial trailer listed. Choose Watch Trailer.","\nआधिकारिक ट्रेलर के लिए Watch Trailer चुनें।","\nOfficial trailer ke liye Watch Trailer chunein.");
        return new Answer(text, List.of(m), offline ? "TMDB unavailable • Local" : "CineBook • Catalog", offline, key);
    }

    private Answer screenings(AssistantQuery q, List<Movie> matches, BigDecimal budget) throws SQLException {
        var l = q.lang();
        var byId = matches.stream().filter(m -> !m.isUpcoming()).collect(Collectors.toMap(Movie::getMovieId, m -> m));
        Map<Integer,Movie> cards = new LinkedHashMap<>();
        List<String> times = new ArrayList<>();
        var ordering = new HashMap<Integer,Integer>();
        for (int i=0; i<matches.size(); i++) ordering.put(matches.get(i).getMovieId(),i);
        var shows = new ArrayList<>(db.screenings(q.today()));
        if (q.has("recommend|recommended|suggest|सुझाओ") || budget!=null)
            shows.sort(Comparator.comparingInt(s -> ordering.getOrDefault(s.movieId(),Integer.MAX_VALUE)));
        for (var s : shows) {
            if ((s.free()<=0 || s.minimum()==null) && (budget!=null || q.has("available|availability|recommend|recommended|suggest|उपलब्ध|सुझाओ"))) continue;
            Movie movie = byId.get(s.movieId());
            if (movie == null) continue;
            if (budget != null && (s.minimum()==null || s.free()==0 || s.minimum().compareTo(budget)>0
                    || q.has("under|below|से कम") && s.minimum().compareTo(budget)==0)) continue;
            if (cards.size() == 3 && !cards.containsKey(s.movieId())) continue;
            cards.put(s.movieId(), movie);
            times.add(movie.getTitle() + " • " + s.venue() + " • " + s.start().toString().replace('T',' ')
                    + " • " + s.free() + l.say(" seats free"," खाली सीटें"," seats khaali")
                    + (s.minimum() == null ? "" : l.say(" • from ₹"," • ₹"," • from ₹") + s.minimum()));
            if (times.size()==6) break;
        }
        if (times.isEmpty()) return local(l.say("No matching upcoming shows","मेल खाने वाले आगामी शो नहीं मिले","Koi matching show nahi mila")
                + (q.today() ? l.say(" today"," आज"," aaj") : "") + (budget == null ? "" : " • ₹" + budget)
                + (matches.size()==1 ? " • " + matches.getFirst().getTitle() : "") + ".", List.of());
        return local(String.join("\n", times) + l.say("\nRecheck seats and prices at checkout.",
                "\nभुगतान से पहले कीमत और सीट फिर जाँचें।","\nCheckout par seats aur price phir check karein."), List.copyOf(cards.values()));
    }
}
