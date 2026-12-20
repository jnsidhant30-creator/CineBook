package com.movieticket.service;

import com.movieticket.dao.MovieDAO;
import com.movieticket.model.*;
import com.movieticket.model.RecommendationData.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/** Scores are ordering points, never probabilities. No IO is performed here. */
public final class RecommendationScoringService {
    public record Weights(double genre, double booking, double saved, double language, double rating,
                          double popularity, double people, double recency) {
        public Weights {
            double sum = 0;
            for (double n : new double[]{genre,booking,saved,language,rating,popularity,people,recency}) {
                if (!Double.isFinite(n) || n < 0) throw new IllegalArgumentException("Invalid weight");
                sum += n;
            }
            if (sum <= 0 || !Double.isFinite(sum)) throw new IllegalArgumentException("Invalid weights");
        }
        public static Weights configured() {
            String[] parts = System.getProperty("cinebook.recommendation.weights","25,20,15,10,10,10,5,5").split(",");
            try {
                if (parts.length == 8) {
                    double[] w = Arrays.stream(parts).mapToDouble(Double::parseDouble).toArray();
                    return new Weights(w[0],w[1],w[2],w[3],w[4],w[5],w[6],w[7]);
                }
            } catch (IllegalArgumentException ignored) { /* use defaults for an invalid runtime override */ }
            return new Weights(25,20,15,10,10,10,5,5);
        }
    }

    // A bounded projection of credits already retrieved by the details screen or assistant.
    private static final Map<Integer,Set<String>> credits = Collections.synchronizedMap(new LinkedHashMap<>() {
        @Override protected boolean removeEldestEntry(Map.Entry<Integer,Set<String>> e) { return size()>512; }
    });
    public static void remember(Integer id, List<String> actors, String director) {
        if (id == null || id <= 0) return;
        Set<String> names = new TreeSet<>();
        (actors==null ? List.<String>of() : actors).stream().limit(5).filter(Objects::nonNull).map(String::strip).filter(RecommendationScoringService::valid)
                .forEach(a -> names.add("actor " + a));
        if (valid(director)) names.add("director " + director.strip());
        if (!names.isEmpty() && !names.equals(credits.put(id,Set.copyOf(names))))
            com.movieticket.util.RecommendationService.creditsChanged();
    }
    private static boolean valid(String name) {
        return name != null && name.matches("[\\p{L}\\p{M} .'-]{2,64}") && !name.isBlank();
    }
    private final Weights w;
    public RecommendationScoringService(Weights weights) { w = weights; }

    private static final java.util.regex.Pattern CATEGORIES = java.util.regex.Pattern.compile("[,/|]");
    private static final java.util.regex.Pattern SERIES = java.util.regex.Pattern.compile("[:：]| - |\\s+(?:part\\s+)?(?:[0-9]+|ii|iii|iv|v)\\b");
    private static Set<String> tokens(String csv, boolean language) {
        if (csv == null || csv.isBlank() || csv.equalsIgnoreCase("N/A")) return Set.of();
        return Arrays.stream(CATEGORIES.split(csv)).map(String::strip).filter(s -> !s.isEmpty())
                .map(s -> language ? MovieDAO.formatLanguage(s) : s)
                .map(s -> s.toLowerCase(Locale.ROOT).replace("sci-fi","science fiction"))
                .filter(s -> !s.equals("unknown") && !s.equals("null") && !s.equals("general"))
                .collect(Collectors.toCollection(TreeSet::new));
    }
    private record Features(Movie movie, Set<String> genres, Set<String> languages, Set<String> people,
                            LocalDate release, double rating, String series) {
        Features(Movie m) {
            this(m,tokens(m.getGenre(),false),tokens(m.getLanguage(),true),
                    m.getTmdbId()==null ? Set.of() : credits.getOrDefault(m.getTmdbId(),Set.of()),
                    m.getReleaseDate()==null ? null : m.getReleaseDate().toLocalDate(),
                    AiConciergeService.rating(m)==null ? 0 : AiConciergeService.rating(m).doubleValue(),
                    SERIES.split(Objects.toString(m.getTitle(),"").toLowerCase(Locale.ROOT),2)[0].trim());
        }
        boolean rated() { return rating > 0 && rating <= 10; }
    }

    private static class Affinity {
        final Map<String,Double> values = new TreeMap<>();
        double max;
        void add(Set<String> labels, double weight) {
            for (String label : labels) max = Math.max(max,values.merge(label,weight,Double::sum));
        }
        double match(Set<String> labels) {
            if (max==0 || labels.isEmpty()) return Double.NaN;
            double best=0;
            for (String label : labels) best=Math.max(best,values.getOrDefault(label,0d));
            return best/max;
        }
        String best(Set<String> labels) {
            return labels.stream().sorted().max(Comparator.comparingDouble(s -> values.getOrDefault(s,0d))).orElse("");
        }
    }

    private record Example(Features features, double weight, Kind kind) {}
    private static class Taste {
        final Affinity genres = new Affinity(), languages = new Affinity(), people = new Affinity();
        final List<Example> bookings = new ArrayList<>(), saved = new ArrayList<>();
        final Set<Integer> booked = new HashSet<>(), seeds = new HashSet<>();
        Taste(Profile p, LocalDate now, boolean historyOnly) {
            if (!historyOnly) {
                genres.add(tokens(p.genres(),false),3);
                languages.add(tokens(p.languages(),true),3);
            }
            for (Signal s : p.signals()) {
                if (s.kind()==Kind.CANCELLED) continue;
                boolean booking = s.kind()==Kind.BOOKED || s.kind()==Kind.VERIFIED;
                if (historyOnly && !booking) continue;
                Features f = new Features(s.movie());
                long age = s.date()==null ? 180 : Math.max(0,ChronoUnit.DAYS.between(s.date(),now));
                double decay = 1 / (1 + age/180d);
                double strength = decay * switch (s.kind()) {
                    case VERIFIED -> 1.5;
                    case FAVORITE -> 1.3;
                    case WATCHLIST -> .8;
                    case VIEW -> .12;
                    default -> 1;
                };
                genres.add(f.genres,strength);
                languages.add(f.languages,strength);
                people.add(f.people,strength);
                if (s.kind()==Kind.VIEW) continue;
                seeds.add(s.movie().getMovieId());
                if (booking) booked.add(s.movie().getMovieId());
                (booking ? bookings : saved).add(new Example(f,Math.min(1,strength),s.kind()));
            }
        }
        boolean cold() { return seeds.isEmpty(); }
    }

    private static boolean sameFilm(Movie a, Movie b) {
        if (a.getMovieId()==b.getMovieId()) return true;
        if (a.getTmdbId()!=null && a.getTmdbId()>0 && a.getTmdbId().equals(b.getTmdbId())) return true;
        return a.getImdbId()!=null && a.getImdbId().startsWith("tt") && a.getImdbId().equals(b.getImdbId());
    }

    private static double similarity(Features a, Features b, boolean booking) {
        boolean sharedCredit = !Collections.disjoint(a.people,b.people);
        int count=0;
        for (String g : a.genres) if (b.genres.contains(g)) count++;
        if (count==0 && !sharedCredit) return 0;
        // Booking similarity emphasizes runtime, era and credits to avoid counting genre twice.
        double overlap = count/(double)Math.max(1,a.genres.size()+b.genres.size()-count);
        double value = overlap*(booking ? .15 : .55);
        if (sharedCredit) value += .35;
        if (!Collections.disjoint(a.languages,b.languages)) value += .12;
        if (a.release!=null && b.release!=null && Math.abs(a.release.getYear()-b.release.getYear())<=5) value+=.14;
        int x=a.movie.getDuration(), y=b.movie.getDuration();
        if (x>0 && y>0 && Math.abs(x-y)<=20) value+=.14;
        return Math.min(1,value);
    }

    private static class Match {
        double value;
        String reason;
        Match(Features candidate,List<Example> examples,boolean booking) {
            value = Double.NaN;
            for (Example example : examples) {
                if (sameFilm(candidate.movie,example.features.movie)) continue;
                if ((candidate.genres.isEmpty() || example.features.genres.isEmpty())
                        && (candidate.people.isEmpty() || example.features.people.isEmpty())) continue;
                if (Double.isNaN(value)) value=0;
                double score = example.weight*similarity(candidate,example.features,booking);
                if (score>value) {
                    value=score;
                    reason=switch (example.kind) {
                        case VERIFIED -> "Similar to a verified ticket";
                        case BOOKED -> "Similar to a confirmed booking";
                        case FAVORITE -> "Similar to a favorite";
                        default -> "Similar to your watchlist";
                    };
                }
            }
        }
    }

    private static class Score {
        double total, weights, strongest;
        String reason = "Explore the CineBook catalog";
        void add(double value, double weight, String why) {
            if (!Double.isFinite(value) || weight<=0) return;
            double contribution = Math.clamp(value,0,1)*weight;
            total += contribution;
            weights += weight;
            if (contribution>strongest && why!=null) { strongest=contribution; reason=why; }
        }
        double result() { return weights==0 ? 0 : total/weights; }
    }
    private record Ranked(Features features, double score, String reason) {}

    public List<RecommendedMovie> rank(Catalog catalog, Profile profile, Set<Integer> available, Category category,
                                       Movie reference, LocalDate today, boolean diverse, int limit) {
        Taste taste = new Taste(profile,today,category==Category.HISTORY);
        Features seed = reference==null ? null : new Features(reference);
        int maxLocal = catalog.localBookings().values().stream().max(Integer::compare).orElse(1);
        List<Ranked> ranked = new ArrayList<>();
        for (Movie movie : catalog.movies()) {
            int id=movie.getMovieId();
            if (id<=0 || movie.getTitle()==null || movie.getTitle().isBlank()) continue;
            Features f=new Features(movie);
            boolean upcoming=f.release!=null && f.release.isAfter(today);
            boolean live=available.contains(id) && !upcoming && f.release!=null;
            if (category==Category.SOON ? !upcoming : upcoming) continue;
            if (category==Category.AVAILABLE && !live) continue;
            if ((category==Category.FOR_YOU || category==Category.HISTORY || category==Category.EXPLORE)
                    && taste.booked.contains(id)) continue;
            double age=f.release==null ? Double.NaN : Math.abs(ChronoUnit.DAYS.between(f.release,today));
            int local=catalog.localBookings().getOrDefault(id,0);
            double external=movie.getTmdbPopularity()==null ? 0 : movie.getTmdbPopularity().doubleValue();
            double popularity=local>0 ? .6+.4*local/maxLocal : external>0 ? external/(external+40) : Double.NaN;
            String source=local>0 ? "CineBook bookings in the last 30 days" : "Saved TMDB popularity";
            if (category==Category.TRENDING) {
                if (local>0 || external>0) ranked.add(new Ranked(f,local>0 ? 1d+(double)local/maxLocal : popularity,source));
                continue;
            }
            if (category==Category.TOP) {
                if (f.rated() && (movie.getTmdbVoteCount()==null || movie.getTmdbVoteCount()>=50))
                    ranked.add(new Ranked(f,f.rating/10,"Rated "+f.rating+"/10"));
                continue;
            }
            if (category==Category.NEW) {
                if (age<=90) ranked.add(new Ranked(f,1/(1+age),"Released "+f.release));
                continue;
            }
            if (category==Category.SIMILAR) {
                if (seed==null || sameFilm(seed.movie,movie)) continue;
                double match=similarity(f,seed,false);
                if (match>0) ranked.add(new Ranked(f,match,"Shared genre or credits with "+reference.getTitle()));
                continue;
            }
            Match booked=new Match(f,taste.bookings,true), saved=new Match(f,taste.saved,false);
            if (category==Category.LIKED) {
                Match best = saved.value>0 && !(booked.value>saved.value) ? saved : booked;
                if (!taste.seeds.contains(id) && best.value>0) ranked.add(new Ranked(f,best.value,best.reason));
                continue;
            }
            double genre=taste.genres.match(f.genres);
            if (category==Category.EXPLORE && genre>=.8) continue;
            Score s=new Score();
            if (category!=Category.EXPLORE) {
                s.add(genre,w.genre,"Matches your interest in "+taste.genres.best(f.genres));
                s.add(booked.value,w.booking,booked.reason);
                s.add(saved.value,w.saved,saved.reason);
                s.add(taste.languages.match(f.languages),w.language,"Language match • "+MovieDAO.formatLanguage(taste.languages.best(f.languages)));
                s.add(taste.people.match(f.people),w.people,"Familiar "+taste.people.best(f.people));
            }
            if (f.rated()) s.add(f.rating/10,w.rating,"Rated "+f.rating+"/10");
            s.add(popularity,w.popularity,source);
            s.add(Math.max(0,1-age/365),w.recency,(upcoming ? "Coming " : "Released ")+f.release);
            if (taste.cold() && live) s.add(1,w.rating+w.popularity,"Upcoming show available");
            ranked.add(new Ranked(f,s.result(),s.reason));
        }
        ranked.sort(Comparator.comparingDouble(Ranked::score).reversed()
                .thenComparingInt(r -> r.features.movie.getMovieId()));
        return select(ranked,diverse,limit);
    }

    // First fill from distinct genres, performers and series, then relax when choices run out.
    private static List<RecommendedMovie> select(List<Ranked> ranked, boolean diverse, int limit) {
        List<RecommendedMovie> result=new ArrayList<>();
        Set<String> genres=new HashSet<>(), people=new HashSet<>(), series=new HashSet<>();

        Set<Integer> chosen=new HashSet<>(), tmdb=new HashSet<>();
        Set<String> imdb=new HashSet<>();
        for (int pass=diverse ? 0 : 1; pass<2; pass++) {
            for (Ranked row : ranked) {
                if (result.size()>=limit) return List.copyOf(result);
                Features f=row.features;
                if (pass==0 && (!f.genres.isEmpty() && genres.containsAll(f.genres)
                        || !Collections.disjoint(f.people,people) || series.contains(f.series))) continue;
                Integer remote=f.movie.getTmdbId();
                String imdbId=f.movie.getImdbId();
                if (chosen.contains(f.movie.getMovieId()) || tmdb.contains(remote) || imdb.contains(imdbId)) continue;
                chosen.add(f.movie.getMovieId());
                if (remote!=null && remote>0) tmdb.add(remote);
                if (imdbId!=null && imdbId.startsWith("tt")) imdb.add(imdbId);
                genres.addAll(f.genres);
                people.addAll(f.people);
                series.add(f.series);
                result.add(new RecommendedMovie(f.movie,(int)Math.round(row.score*1000),row.reason));
            }
        }
        return List.copyOf(result);
    }
}
