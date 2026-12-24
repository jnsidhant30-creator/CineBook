package com.movieticket.controller;

import com.movieticket.dao.MovieDAO;
import com.movieticket.dao.TheatreDAO;
import com.movieticket.dao.UserDAO;
import com.movieticket.model.Movie;
import com.movieticket.model.RecommendationData.*;
import com.movieticket.view.RecommendationView.Action;
import com.movieticket.model.Show;
import com.movieticket.model.Theatre;
import com.movieticket.model.User;
import com.movieticket.util.UserSession;
import com.movieticket.view.MovieListView;
import com.movieticket.view.UserDashboardFrame;
import com.movieticket.view.MovieDetailsView;
import com.movieticket.view.ShowSelectionView;
import java.awt.Dimension;
import java.awt.Image;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.util.*;

/**
 * Controller for User Dashboard & Movie Browsing Module (Phase 12).
 *
 * Responsibilities:
 * - Role-based authorization verification (USER or logged-in accounts)
 * - Browsing and searching active movies from MySQL via MovieDAO
 * - Filtering movies by Genre
 * - Displaying selected movie metadata (Title, Genre, Duration, Language, Rating, Description)
 * - Loading available theatres and shows for the selected movie via ShowDAO and TheatreDAO
 * - Filtering available showtimes by Theatre and Date
 * - Handling empty states and database connection exceptions
 * - Safe session termination & logout workflow
 */
public class UserDashboardController {

    private final UserDashboardFrame view;
    private final MovieDAO movieDAO;
    private final TheatreDAO theatreDAO;
    private volatile com.movieticket.dao.WatchlistDAO watchlistDAO;
    private volatile com.movieticket.dao.FavoriteDAO favoriteDAO;
    private volatile com.movieticket.dao.RecentlyViewedDAO recentlyViewedDAO;
    private final User owner = UserSession.getInstance().getCurrentUser();
    private final com.movieticket.util.WindowTasks tasks = new com.movieticket.util.WindowTasks("dashboard-",3,12);
    private final NotificationController notificationController = new NotificationController();
    private final com.movieticket.util.RecommendationService recommendationService = com.movieticket.util.RecommendationService.SHARED;
    private final com.movieticket.util.CinePointsService cinePointsService = new com.movieticket.util.CinePointsService();
    private AssistantController chat;
    private BookingController bookingController;
    private TmdbController tmdbController;
    private boolean detailsBound, recommendationsBound, walletBusy, loading, closed;
    private long catalogVersion, searchVersion;
    private java.util.concurrent.Future<?> heroPoster;
    private volatile Map<Integer, Theatre> theatreMap = Map.of();
    private List<Show> currentMovieShows = new ArrayList<>();
    private Movie selectedMovie = null;

    public UserDashboardController(UserDashboardFrame view) {
        this.view = view;
        this.movieDAO = new MovieDAO();
        this.theatreDAO = new TheatreDAO();
        checkUserAccess();
        view.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosed(java.awt.event.WindowEvent e) { close(); }
        });
        view.setAssistantAction(e -> {
            if (chat == null) bindAssistant();
            view.showCard("AI Assistant");
            view.getMovieAssistantView().getInputField().requestFocusInWindow();
            updateNotificationBadge();
        });
        initViewListeners();
        SwingUtilities.invokeLater(() -> {
            if (!active()) return;
            loadMovies();
            tasks.submit(() -> {
                ensureSavedDaos();
                initTheatreCache();
                return true;
            }, ok -> { if (active()) checkAndShowPreferences(); },
               failure -> System.err.println("Could not initialize saved movie data."));
            updateNotificationBadge();
        });
    }

    private boolean active() {
        return !closed && owner != null && view.isDisplayable() && UserSession.getInstance().getCurrentUser() == owner;
    }

    private void close() {
        if (closed) return;
        closed = true;
        tasks.close();
        if (chat != null) chat.close();
        if (bookingController != null) bookingController.stopDashboardTimers();
        if (heroPoster != null) heroPoster.cancel(true);
        view.releaseResources();
    }

    private synchronized void ensureSavedDaos() {
        if (watchlistDAO == null) watchlistDAO = new com.movieticket.dao.WatchlistDAO();
        if (favoriteDAO == null) favoriteDAO = new com.movieticket.dao.FavoriteDAO();
        if (recentlyViewedDAO == null) recentlyViewedDAO = new com.movieticket.dao.RecentlyViewedDAO();
    }

    private BookingController booking() {
        if (bookingController == null) {
            bookingController = new BookingController();
            bookingController.bindUserWorkflow(view);
        }
        return bookingController;
    }

    private TmdbController tmdb() {
        if (tmdbController == null) tmdbController = new TmdbController();
        return tmdbController;
    }

    private void bindAssistant() {
        this.chat = new AssistantController(view.getMovieAssistantView(), new com.movieticket.service.AiConciergeService());
        com.movieticket.view.MovieAssistantView assistantView = view.getMovieAssistantView();
        assistantView.onMovie(movie -> handleMovieCardClick(movie), (movie, key) -> {
            String year = movie.getReleaseDate() == null ? null : movie.getReleaseDate().toString().substring(0,4);
            if (key != null) {
                new com.movieticket.view.TrailerDialog(view, movie.getTitle(), key, year).setVisible(true);
            } else {
                selectedMovie = movie;
                handleWatchTrailer();
            }
        }, movie -> {
            handleMovieCardClick(movie);
            view.getShowSelectionView().getMovieTitleLabel().setText(movie.getTitle());
            view.getShowSelectionView().getShowsContainer().removeAll();
            view.showCard("Select Show");
        });
    }

    private void checkUserAccess() {
        User currentUser = UserSession.getInstance().getCurrentUser();
        if (currentUser == null) {
            JOptionPane.showMessageDialog(view,
                    "Please log in to access the Movie Browsing portal.",
                    "Authentication Required", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void checkAndShowPreferences() {
        User currentUser = UserSession.getInstance().getCurrentUser();
        if (currentUser != null && "CUSTOMER".equalsIgnoreCase(currentUser.getRole())) {
            new SwingWorker<Boolean, Void>() {
                @Override
                protected Boolean doInBackground() {
                    com.movieticket.dao.RecommendationDAO recDao = new com.movieticket.dao.RecommendationDAO();
                    return recDao.getUserPreference(currentUser.getUserId()) == null;
                }
                @Override
                protected void done() {
                    try {
                        if (get() && view.isDisplayable() && UserSession.getInstance().getCurrentUser()==currentUser) {
                            com.movieticket.view.PreferencesDialog dialog = new com.movieticket.view.PreferencesDialog(view, currentUser.getUserId());
                            dialog.setVisible(true);
                            if (dialog.getResultPreference() != null && UserSession.getInstance().getCurrentUser()==currentUser) {
                                new SwingWorker<Void, Void>() {
                                    @Override
                                    protected Void doInBackground() {
                                        new com.movieticket.dao.RecommendationDAO().saveUserPreference(dialog.getResultPreference());
                                        return null;
                                    }
                                }.execute();
                            }
                        }
                    } catch (Exception ignored) {}
                }
            }.execute();
        }
    }

    private void initTheatreCache() {
        try {
            List<Theatre> theatres = theatreDAO.getAllTheatres();
            var next = new HashMap<Integer, Theatre>();
            for (Theatre t : theatres) next.put(t.getTheatreId(),t);
            theatreMap = Map.copyOf(next);
        } catch (Exception e) {
            System.err.println("[UserDashboardController] Error caching theatres: " + e.getMessage());
        }
    }

    private void initViewListeners() {
        // Welcome message
        if (UserSession.getInstance().getCurrentUser() != null) {
            view.setWelcomeMessage(UserSession.getInstance().getCurrentUser().getUsername());
        }

        // Notification Bell Listener
        view.getNotificationBellButton().addActionListener(e -> handleNotificationBellClick());

        // Sidebar Navigation Listeners
        view.setBrowseMoviesAction(e -> {
            loadMovies();
            updateNotificationBadge();
            view.showCard("Browse Movies");
        });
        view.setRecommendationsAction(e -> {
            if (!recommendationsBound) {
                view.getRecommendationView().bind(this::loadRecommendations,this::recommendationAction);
                recommendationsBound = true;
            }
            updateNotificationBadge();
            view.showCard("Recommendations");
            loadRecommendations(false);
        });
        view.setMyBookingsAction(e -> {
            booking().loadUserBookingHistory();
            updateNotificationBadge();
            view.showCard("My Bookings");
        });
        view.setWatchlistAction(e -> {
            view.getWatchlistView().setOnBookMovieCallback(movie -> recommendationAction(movie,Action.BOOK));
            User current = UserSession.getInstance().getCurrentUser();
            if (current != null) {
                view.getWatchlistView().loadWatchlist(current.getUserId());
            }
            updateNotificationBadge();
            view.showCard("My Watchlist");
        });
        view.setCinePointsAction(e -> {
            if (!active() || walletBusy) return;
            view.showCard("CinePoints");
            walletBusy = true;
            int id = owner.getUserId();
            record Wallet(int balance, List<com.movieticket.model.CinePointsTransaction> history,
                    com.movieticket.util.CinePointsLoyaltyService.LoyaltyTierDetails tier) {}
            tasks.submit(() -> new Wallet(cinePointsService.getBalance(id), cinePointsService.getTransactionHistory(id),
                    new com.movieticket.util.CinePointsLoyaltyService().getLoyaltyDetails(id)), data -> {
                walletBusy = false;
                if (!active()) return;
                var tier = data.tier();
                var wallet = view.getCinePointsWalletView();
                wallet.updateLoyaltyLevel(tier.currentTier,tier.progressPercentage,
                        tier.pointsNeededForNextTier+" pts to "+tier.nextTier,"Lifetime Earned: "+tier.lifetimeEarnedPoints+" pts");
                wallet.updateWallet(data.balance(),data.history());
            }, failure -> {
                walletBusy = false;
                if (active()) JOptionPane.showMessageDialog(view,"Could not load CinePoints. Try again.");
            });
            updateNotificationBadge();
        });

        view.setLogoutAction(e -> handleLogout());
        view.setProfileAction(e -> handleProfileClick());
        view.setNotificationsAction(e -> handleNotificationBellClick());

        MovieListView movieListView = view.getMovieListView();

        // Hero Section Buttons
        view.getMovieListView().getBtnWatchTrailer().addActionListener(e -> handleWatchTrailer());
        view.getMovieListView().getBtnBookTickets().addActionListener(e -> {
            if (selectedMovie != null) {
                view.getShowSelectionView().getMovieTitleLabel().setText(selectedMovie.getTitle());
                loadShowsForMovie(selectedMovie.getMovieId());
                view.showCard("Select Show");
            }
        });
        view.getMovieListView().getBtnFavorite().addActionListener(e -> handleFavoriteToggle());

        // Search & Refresh
        view.getHeaderSearchField().addActionListener(e -> handleMovieSearch());
        movieListView.getSearchField().addActionListener(e -> handleMovieSearch());
        movieListView.getSearchButton().addActionListener(e -> handleMovieSearch());
        view.setAiSearchAction(e -> handleAiSearch());
        movieListView.getRefreshButton().addActionListener(e -> handleRefresh());

        // Genre & Language Filters
        movieListView.getGenreFilterCombo().addActionListener(e -> handleMovieSearch());
        movieListView.getLanguageFilterCombo().addActionListener(e -> handleMovieSearch());

    }

    private void bindDetails() {
        if (detailsBound) return;
        detailsBound = true;
        MovieDetailsView detailsView = view.getMovieDetailsView();
        // City, Theatre & Date Filters (Now on ShowSelectionView)
        ShowSelectionView showView = view.getShowSelectionView();
        showView.getCityCombo().addActionListener(e -> filterShowsTable());
        showView.getTheatreCombo().addActionListener(e -> filterShowsTable());
        showView.getDateCombo().addActionListener(e -> filterShowsTable());

        // Action bindings for Show Selection are now dynamic inside populateShowsTable
        showView.getBackButton().addActionListener(e -> view.showCard("Movie Details"));

        // Bottom Action Buttons
        detailsView.getBtnBookTickets().addActionListener(e -> {
            if (selectedMovie != null) {
                view.getShowSelectionView().getMovieTitleLabel().setText(selectedMovie.getTitle());
                loadShowsForMovie(selectedMovie.getMovieId());
                view.showCard("Select Show");
            }
        });

        detailsView.getBtnWatchTrailer().addActionListener(e -> handleWatchTrailer());
        detailsView.getTrailerPanel().addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                handleWatchTrailer();
            }
        });
        detailsView.getBackButton().addActionListener(e -> {
            selectedMovie = null;
            view.showCard("Browse Movies");
        });
        detailsView.getBtnWatchlist().addActionListener(e -> handleWatchlistToggle());
        detailsView.getBtnFavorite().addActionListener(e -> handleFavoriteToggle());
    }

    private void handleWatchTrailer() {
        if (selectedMovie == null) return;
        String yearStr = selectedMovie.getReleaseDate() != null ? String.valueOf(selectedMovie.getReleaseDate().toLocalDate().getYear()) : null;
        
        if (selectedMovie.getTmdbId() != null && selectedMovie.getTmdbId() > 0) {
            fetchAndShowTrailer(selectedMovie.getTmdbId(), yearStr);
            return;
        }

        // Just-in-time fallback for trailers
        new SwingWorker<Integer, Void>() {
            @Override
            protected Integer doInBackground() {
                String query = selectedMovie.getTitle() + (yearStr != null ? " " + yearStr : "");
                java.util.List<com.movieticket.model.TmdbMovie> results = new com.movieticket.util.TmdbMovieService().searchMovies(query);
                if (results != null && !results.isEmpty()) {
                    return results.get(0).getTmdbId();
                }
                return 0;
            }
            @Override
            protected void done() {
                try {
                    Integer tId = get();
                    if (tId != null && tId > 0) {
                        fetchAndShowTrailer(tId, yearStr);
                    } else {
                        com.movieticket.view.TrailerDialog dialog = new com.movieticket.view.TrailerDialog(view, selectedMovie.getTitle(), null, yearStr);
                        dialog.setVisible(true);
                    }
                } catch (Exception e) {
                    com.movieticket.view.TrailerDialog dialog = new com.movieticket.view.TrailerDialog(view, selectedMovie.getTitle(), null, yearStr);
                    dialog.setVisible(true);
                }
            }
        }.execute();
    }

    private void fetchAndShowTrailer(int tmdbId, String yearStr) {
        tmdb().loadMovieDetails(tmdbId, fullTmdb -> {
            SwingUtilities.invokeLater(() -> {
                com.movieticket.view.TrailerDialog dialog = new com.movieticket.view.TrailerDialog(view, selectedMovie.getTitle(), fullTmdb.getTrailerKey(), yearStr);
                dialog.setVisible(true);
            });
        }, err -> {
            SwingUtilities.invokeLater(() -> {
                com.movieticket.view.TrailerDialog dialog = new com.movieticket.view.TrailerDialog(view, selectedMovie.getTitle(), null, yearStr);
                dialog.setVisible(true);
            });
        }, null);
    }

    private void handleStartBookingFromShow(Show show) {
        if (selectedMovie!=null && selectedMovie.getMovieId()==show.getMovieId())
            booking().startBookingFlowForShow(show,selectedMovie,theatreMap.get(show.getTheatreId()));
    }

    private static volatile boolean startupSyncDone = false;

    private void triggerStartupSyncIfNeeded() {
        if (startupSyncDone || Boolean.parseBoolean(System.getenv("CINEBOOK_SKIP_STARTUP_SYNC"))) return;
        startupSyncDone = true;

        // Preserve the original first-run seed and catalog sync, after local content is usable.
        tasks.submit(() -> {
            if (movieDAO.countMovies()==0) com.movieticket.util.DatabaseSeeder.seed2026Movies();
            else if (com.movieticket.util.TmdbConfig.isConfigured())
                com.movieticket.util.DatabaseSeeder.syncLiveMoviesFromTmdb(null,null);
            else return false;
            return true;
        }, changed -> {
            if (changed && active() && view.getHeaderSearchField().getText().isBlank()
                    && view.getMovieListView().getSearchField().getText().isBlank()) loadMovies();
        }, failure -> System.err.println("Movie sync unavailable. Keeping the local catalog."));
    }

    private record Featured(Set<Integer> shows, List<Movie> movies) {}

    public void loadMovies() {
        if (!active() || loading) return;
        loading = true;
        long version = ++catalogVersion;
        var list = view.getMovieListView();
        list.getRefreshButton().setEnabled(false);
        list.showSearchResults(false);
        if (heroPoster != null) heroPoster.cancel(true);
        if (list.getNowShowingGridPanel().getComponentCount()==0) {
            list.getHeroTitleLabel().setText("Loading movies...");
            list.getBtnBookTickets().setEnabled(false);
        }
        tasks.submit(() -> new Featured(new com.movieticket.dao.RecommendationDAO().available(),
                movieDAO.getNowShowingMovies(18)), first -> {
            if (!active() || version != catalogVersion) return;
            var movies = first.movies();
            populateSectionGrid(list.getNowShowingGridPanel(),movies,first.shows());
            Movie hero = movies.isEmpty() ? null : movies.getFirst();
            if (list.isShowing() || selectedMovie == null) selectedMovie = hero;
            list.setHeroMovie(hero,null);
            list.getBtnBookTickets().setEnabled(hero!=null && first.shows().contains(hero.getMovieId()));
            if (hero != null) heroPoster = com.movieticket.util.ImageLoader.request(
                    () -> com.movieticket.util.ImageLoader.loadMoviePoster(hero,"w342",100,130),
                    image -> { if (active() && catalogVersion==version) list.setHeroMovie(hero,image); });
            tasks.submit(() -> List.of(movieDAO.getLatestMovies(18), movieDAO.getUpcomingMovies(18),
                    movieDAO.getBollywoodAndIndianMovies(18), movieDAO.getPopularMovies(18)), sections -> {
                if (!active() || version != catalogVersion) return;
                var grids=List.of(list.getLatestReleasesGridPanel(),list.getUpcomingGridPanel(),
                        list.getIndianCinemaGridPanel(),list.getPopularGridPanel());
                for (int i=0; i<grids.size(); i++) {
                    int index = i;
                    SwingUtilities.invokeLater(() -> {
                        if (active() && version==catalogVersion)
                            populateSectionGrid(grids.get(index),sections.get(index),first.shows());
                    });
                }
                loading=false;
                list.getRefreshButton().setEnabled(true);
                triggerStartupSyncIfNeeded();
            }, failure -> loadFailed(version));
        }, failure -> loadFailed(version));
    }

    private void loadFailed(long version) {
        if (!active() || version!=catalogVersion) return;
        loading=false;
        var list=view.getMovieListView();
        list.getRefreshButton().setEnabled(true);
        list.getHeroTitleLabel().setText("Movies unavailable. Refresh to retry.");
    }

    private void populateSectionGrid(JPanel gridPanel, List<Movie> movies, Set<Integer> movieIdsWithShows) {
        gridPanel.removeAll();
        if (movies != null) appendMovies(gridPanel,movies,movieIdsWithShows,0);
    }

    static int pageEnd(int offset,int count) { return Math.min(offset+6,count); }

    private void appendMovies(JPanel gridPanel,List<Movie> movies,Set<Integer> movieIdsWithShows,int offset) {
        int end=pageEnd(offset,movies.size());
        for (Movie m : movies.subList(offset,end)) {
            boolean hasShows = movieIdsWithShows != null && movieIdsWithShows.contains(m.getMovieId());
            com.movieticket.view.components.MovieCardPanel card = new com.movieticket.view.components.MovieCardPanel(m, hasShows);
            card.setOnClickAction(() -> handleMovieCardClick(m));
            if (hasShows && !"UPCOMING".equalsIgnoreCase(m.getStatusCalculated())) {
                card.setOnBookAction(() -> {
                    selectedMovie = m;
                    view.getShowSelectionView().getMovieTitleLabel().setText(m.getTitle());
                    loadShowsForMovie(m.getMovieId());
                    view.showCard("Select Show");
                });
            } else {
                card.setOnBookAction(() -> handleMovieCardClick(m));
            }
            gridPanel.add(card);
        }
        if (end<movies.size()) {
            JButton more = new JButton("Show More");
            more.addActionListener(e -> {
                gridPanel.remove(more);
                appendMovies(gridPanel,movies,movieIdsWithShows,end);
            });
            gridPanel.add(more);
        }
        gridPanel.revalidate();
        gridPanel.repaint();
    }
    
    private void handleTmdbCardClick(com.movieticket.model.TmdbMovie tmdb) {
        // If it's already in our DB, just open the regular movie view
        Optional<Movie> existing = movieDAO.findByTmdbId(tmdb.getTmdbId());
        if (existing.isPresent()) {
            handleMovieCardClick(existing.get());
            return;
        }
        
        bindDetails();
        // Map to temporary Movie
        Movie tempMovie = new Movie();
        tempMovie.setMovieId(-1); // denotes not in DB
        tempMovie.setTitle(tmdb.getTitle());
        tempMovie.setGenre(tmdb.getPrimaryGenre());
        tempMovie.setDuration(tmdb.getRuntime());
        tempMovie.setLanguage(tmdb.getOriginalLanguage());
        tempMovie.setTmdbId(tmdb.getTmdbId());
        tempMovie.setTmdbPosterPath(tmdb.getPosterPath());
        tempMovie.setTmdbBackdropPath(tmdb.getBackdropPath());
        
        double r = tmdb.getVoteAverage();
        tempMovie.setRating(java.math.BigDecimal.valueOf(r).setScale(1, java.math.RoundingMode.HALF_UP));
        
        if (tmdb.getReleaseDate() != null && tmdb.getReleaseDate().length() >= 10) {
            try {
                tempMovie.setReleaseDate(java.sql.Date.valueOf(tmdb.getReleaseDate().substring(0, 10)));
            } catch (Exception ignored) {}
        }
        
        selectedMovie = tempMovie;
        view.showCard("Movie Details");
        
        MovieDetailsView detailsView = view.getMovieDetailsView();
        String yearRuntimeGenre = (tmdb.getRuntime() > 0 ? tmdb.getRuntime() + " min \u2022 " : "") + tmdb.getPrimaryGenre();
        String ratingStr = "\u2605 " + tempMovie.getRating().toPlainString() + " / 10";
        
        detailsView.updateMovieDetails(
            tmdb.getTitle(),
            ratingStr,
            yearRuntimeGenre,
            tempMovie.getLanguage(),
            tmdb.getOverview(),
            "N/A", "N/A", "N/A", null
        );
        
        detailsView.getBtnBookTickets().setEnabled(false);
        detailsView.getBtnBookTickets().setText("NOT AVAILABLE IN CINEMAS");
        detailsView.getBtnWatchlist().setEnabled(false);
        detailsView.getBtnFavorite().setEnabled(false);
        
        // Trailer button remains enabled by default, TrailerDialog handles fallbacks
        // detailsView.setTrailerState(false);
        
        // Load details (poster, backdrop, trailer, cast) asynchronously
        tmdb().loadMovieDetails(tmdb.getTmdbId(), fullTmdb -> {
            
            // Calculate text properties here so they can be captured by both invokeLater and SwingWorker
            final String plot = fullTmdb.getOverview() != null && !fullTmdb.getOverview().isBlank() ? fullTmdb.getOverview() : "No description available.";
            String d = "N/A";
            for (com.movieticket.model.TmdbCrewMember c : fullTmdb.getCrew()) {
                if ("Director".equalsIgnoreCase(c.getJob())) {
                    d = c.getName();
                    break;
                }
            }
            final String director = d;
            
            StringBuilder cs = new StringBuilder();
            for (int i = 0; i < Math.min(3, fullTmdb.getCast().size()); i++) {
                cs.append(fullTmdb.getCast().get(i).getName());
                if (i < 2 && i < fullTmdb.getCast().size() - 1) cs.append(", ");
            }
            final String castStr = cs.length() > 0 ? cs.toString() : "N/A";
            
            SwingUtilities.invokeLater(() -> {
                detailsView.updateMovieDetails(
                    fullTmdb.getTitle(),
                    ratingStr,
                    yearRuntimeGenre,
                    tempMovie.getLanguage(),
                    plot,
                    director,
                    "N/A",
                    castStr,
                    null // poster will be set by image loader
                );
                
                // Set trailer if available
                if (fullTmdb.getTrailerKey() != null && !fullTmdb.getTrailerKey().isBlank()) {
                    detailsView.setTrailerState(true);
                }
            });
            
            // Load Images
            new SwingWorker<Image[], Void>() {
                @Override
                protected Image[] doInBackground() {
                    Image poster = com.movieticket.util.ImageLoader.loadTmdbImage(fullTmdb.getPosterPath(), "w342");
                    Image backdrop = com.movieticket.util.ImageLoader.loadTmdbImage(fullTmdb.getBackdropPath(), "w1280");
                    return new Image[]{poster, backdrop};
                }
                @Override
                protected void done() {
                    try {
                        Image[] imgs = get();
                        if (imgs[0] != null) {
                            Image scaled = imgs[0].getScaledInstance(300, 450, Image.SCALE_SMOOTH);
                            detailsView.updateMovieDetails(fullTmdb.getTitle(), ratingStr, yearRuntimeGenre, tempMovie.getLanguage(), plot, director, "N/A", castStr, scaled);
                        }
                        if (imgs[1] != null) {
                            detailsView.setBackdropImage(imgs[1]);
                        }
                    } catch (Exception ignored) {}
                }
            }.execute();
        }, null, null);
    }

    private void loadRecommendations(boolean force) {
        var panel = view.getRecommendationView();
        if (panel.busy()) return;
        if (force) recommendationService.refresh();
        requestRecommendations(null,null);
    }

    private void requestRecommendations(Movie movie, Action change) {
        var panel = view.getRecommendationView();
        User owner = UserSession.getInstance().getCurrentUser();
        if (owner==null || panel.busy()) return;
        var category = panel.category();
        panel.showLoading();
        new SwingWorker<Page,Void>() {
            @Override protected Page doInBackground() throws Exception {
                if (change!=null && !toggle(owner,movie.getMovieId(),change))
                    throw new java.sql.SQLException("Saved movie update failed");
                return recommendationService.page(owner,category,null);
            }
            @Override protected void done() {
                if (!view.isDisplayable() || UserSession.getInstance().getCurrentUser()!=owner) return;
                try { panel.display(get()); }
                catch (Exception failed) { panel.failed(); }
            }
        }.execute();
    }

    private void recommendationAction(Movie movie, Action action) {
        switch (action) {
            case DETAILS -> handleMovieCardClick(movie);
            case BOOK -> {
                handleMovieCardClick(movie);
                view.getShowSelectionView().getMovieTitleLabel().setText(movie.getTitle());
                view.getShowSelectionView().getShowsContainer().removeAll();
                view.showCard("Select Show");
            }
            default -> requestRecommendations(movie,action);
        }
    }

    private boolean toggle(User owner,int id,Action action) {
        if (UserSession.getInstance().getCurrentUser()!=owner) return false;
        ensureSavedDaos();
        int user=owner.getUserId();
        boolean favorite=action==Action.FAVORITE;
        boolean saved=favorite ? favoriteDAO.isFavorited(user,id) : watchlistDAO.isWatchlisted(user,id);
        if (UserSession.getInstance().getCurrentUser()!=owner) return false;
        if (favorite) return saved ? favoriteDAO.removeFromFavorites(user,id) : favoriteDAO.addToFavorites(user,id);
        return saved ? watchlistDAO.removeFromWatchlist(user,id) : watchlistDAO.addToWatchlist(user,id);
    }

    private void populateMovieTable(List<Movie> movies, Set<Integer> showsSet) {
        view.getMovieListView().showSearchResults(true);
        JPanel gridPanel = view.getMovieListView().getSearchResultsGridPanel();
        populateSectionGrid(gridPanel, movies, showsSet);
    }

    private void handleMovieSearch() {
        long request=++searchVersion;
        String keyword = view.getHeaderSearchField().getText().trim();
        if (keyword.isEmpty() && view.getMovieListView().getSearchField() != null) {
            keyword = view.getMovieListView().getSearchField().getText().trim();
        }
        String selectedGenre = (String) view.getMovieListView().getGenreFilterCombo().getSelectedItem();
        String selectedLanguage = (String) view.getMovieListView().getLanguageFilterCombo().getSelectedItem();

        boolean noKeyword = keyword.isEmpty();
        boolean noGenre = selectedGenre == null || selectedGenre.startsWith("All") || selectedGenre.equals("Genre");
        boolean noLang = selectedLanguage == null || selectedLanguage.startsWith("All") || selectedLanguage.equals("Language");

        if (noKeyword && noGenre && noLang) {
            view.getMovieListView().showSearchResults(false);
            return;
        }

        view.getMovieListView().showSearchResults(true);
        JPanel resultsGrid = view.getMovieListView().getSearchResultsGridPanel();
        resultsGrid.removeAll();
        resultsGrid.add(new JLabel(" Searching movies..."));
        resultsGrid.revalidate();
        resultsGrid.repaint();

        final String searchKey = keyword;
        new SwingWorker<List<Movie>, Void>() {
            private Set<Integer> showsSet;
            @Override
            protected List<Movie> doInBackground() {
                showsSet = movieDAO.getMovieIdsWithShows();
                return movieDAO.filterMovies(searchKey, selectedGenre, selectedLanguage);
            }

            @Override
            protected void done() {
                try {
                    if (!active() || request!=searchVersion) return;
                    List<Movie> results = get();
                    resultsGrid.removeAll();
                    if (results == null || results.isEmpty()) {
                        JLabel emptyLbl = new JLabel(" No movies found matching search / filter criteria.");
                        emptyLbl.setForeground(com.movieticket.util.CineBookTheme.TEXT_MUTED);
                        emptyLbl.setFont(com.movieticket.util.ThemeManager.getFont(java.awt.Font.ITALIC, 14));
                        resultsGrid.add(emptyLbl);
                    } else {
                        populateSectionGrid(resultsGrid, results, showsSet);
                    }
                    resultsGrid.revalidate();
                    resultsGrid.repaint();
                } catch (Exception ex) {
                    System.err.println("[UserDashboardController] Error searching movies: " + ex.getMessage());
                }
            }
        }.execute();
    }

    private void applyGenreFilter() {
        handleMovieSearch();
    }

    private void handleAiSearch() {
        String query = view.getHeaderSearchField().getText().trim();
        if (query.isEmpty()) return;

        long request=++searchVersion;
        // Try exact match first
        JPanel gridPanel = view.getMovieListView().getMoviesGridPanel();
        gridPanel.removeAll();
        gridPanel.add(new JLabel(" ✨ AI is analyzing your search..."));
        gridPanel.revalidate();
        gridPanel.repaint();

        new SwingWorker<List<Movie>, Void>() {
            private Set<Integer> showsSet;
            @Override
            protected List<Movie> doInBackground() {
                showsSet = movieDAO.getMovieIdsWithShows();
                List<Movie> exactMatches = movieDAO.searchMovies(query);
                if (!exactMatches.isEmpty()) return exactMatches;
                // Get AI extracted criteria
                com.movieticket.model.MovieSearchCriteria criteria = new com.movieticket.service.KieMovieAssistantService().parseSearchCriteria(query, null);
                
                if (criteria == null) {
                    return null; // Fallback or error
                }
                
                // If similarity keyword exists, find the movie and use its genre
                if (criteria.getSimilarityKeyword() != null && !criteria.getSimilarityKeyword().isEmpty()) {
                    List<Movie> simMatches = movieDAO.searchMovies(criteria.getSimilarityKeyword());
                    if (!simMatches.isEmpty()) {
                        String genre = simMatches.get(0).getGenre();
                        if (genre != null) {
                            criteria.setGenre(genre);
                        }
                    }
                }
                
                return movieDAO.smartSearch(criteria);
            }

            @Override
            protected void done() {
                try {
                    if (!active() || request!=searchVersion) return;
                    List<Movie> results = get();
                    if (results == null) {
                        JOptionPane.showMessageDialog(view, "Failed to perform AI Search. Please check AI Service configuration.", "AI Search Error", JOptionPane.ERROR_MESSAGE);
                        handleRefresh();
                    } else if (results.isEmpty()) {
                        JOptionPane.showMessageDialog(view, "No movies found matching your AI search criteria.", "AI Search", JOptionPane.INFORMATION_MESSAGE);
                        gridPanel.removeAll();
                        gridPanel.revalidate();
                        gridPanel.repaint();
                    } else {
                        populateMovieTable(results,showsSet);
                        view.getMovieListView().getGenreFilterCombo().setSelectedIndex(0);
                        view.getMovieListView().getLanguageFilterCombo().setSelectedIndex(0);
                    }
                } catch (Exception e) {
                    System.err.println("[UserDashboardController] Error in AI Search: " + e.getMessage());
                    handleRefresh();
                }
            }
        }.execute();
    }

    private void handleMovieCardClick(Movie movie) {
        if (movie == null || !active()) return;
        bindDetails();
        selectedMovie = movie;
        User currentUser = com.movieticket.util.UserSession.getInstance().getCurrentUser();
        final int userId = currentUser != null ? currentUser.getUserId() : 0;
        final int capturedMovieId = movie.getMovieId();

        // 1. Show Movie Details View immediately
        view.showCard("Movie Details");
        
        // 2. Setup base data from local MySQL DB
        MovieDetailsView detailsView = view.getMovieDetailsView();
        
        String yearRuntimeGenre = (movie.getDuration() > 0 ? movie.getDuration() + " min \u2022 " : "") + (movie.getGenre() != null ? movie.getGenre() : "");
        String ratingStr = "\u2605 " + (movie.getRating() != null ? movie.getRating().toPlainString() : "0.0") + " / 10";
        
        detailsView.setBaseDetails(movie.getTitle(), ratingStr, yearRuntimeGenre, movie.getLanguage());
        detailsView.setPlot("Loading description...");
        detailsView.setCastAndCrew("Loading...", "Loading...", "Loading...");
        detailsView.setPoster(null);

        // 3. Initial Button States
        detailsView.getBtnBookTickets().setEnabled(false);
        detailsView.getBtnWatchlist().setEnabled(false);
        detailsView.getBtnFavorite().setEnabled(false);
        detailsView.getBtnWatchTrailer().setEnabled(false);
        boolean isUpcoming = "UPCOMING".equalsIgnoreCase(movie.getStatusCalculated()) || movie.isUpcoming();
        if (isUpcoming) {
            detailsView.getBtnBookTickets().setText("COMING SOON (TICKETS NOT OPEN)");
            detailsView.getBtnBookTickets().setEnabled(false);
        } else {
            detailsView.getBtnBookTickets().setText("CHECKING SHOWTIMES...");
            detailsView.getBtnBookTickets().setEnabled(false);
        }

        // 4. Asynchronously record view and fetch watchlist/favorite statuses
        if (userId > 0) {
            new SwingWorker<boolean[], Void>() {
                @Override
                protected boolean[] doInBackground() {
                    ensureSavedDaos();
                    if (currentUser!=UserSession.getInstance().getCurrentUser()) throw new java.util.concurrent.CancellationException();
                    recentlyViewedDAO.recordView(userId, capturedMovieId);
                    boolean isW = watchlistDAO.isWatchlisted(userId, capturedMovieId);
                    boolean isF = favoriteDAO.isFavorited(userId, capturedMovieId);
                    return new boolean[]{isW, isF};
                }
                @Override
                protected void done() {
                    if (selectedMovie!=movie || !view.isDisplayable() || UserSession.getInstance().getCurrentUser()!=currentUser) return;
                    try {
                        boolean[] flags = get();
                        detailsView.getBtnWatchlist().setEnabled(true);
                        detailsView.getBtnFavorite().setEnabled(true);
                        detailsView.setWatchlistState(flags[0]);
                        detailsView.setFavoriteState(flags[1]);
                    } catch (Exception failure) { System.err.println("Saved movie status unavailable."); }
                }
            }.execute();
        }

        String releaseYearStr = movie.getReleaseDate() != null ? String.valueOf(movie.getReleaseDate().toLocalDate().getYear()) : null;

        // 5. Independent Trailer Worker
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() {
                return com.movieticket.util.MovieTrailerService.getInstance().getTrailerUrl(movie.getTitle(), releaseYearStr);
            }
            @Override
            protected void done() {
                if (selectedMovie!=movie || !view.isDisplayable() || UserSession.getInstance().getCurrentUser()!=currentUser) return;
                try {
                    String trailerUrl = get();
                    if (trailerUrl != null && !trailerUrl.isBlank()) {
                        detailsView.setTrailerState(true);
                    }
                } catch (Exception ex) {}
            }
        }.execute();

        // 6. Independent TMDB / OMDb Metadata Worker
        new SwingWorker<Object[], Void>() {
            @Override
            protected Object[] doInBackground() {
                Object[] result = new Object[6]; // [0]plot, [1]director, [2]writer, [3]stars, [4]posterImage, [5]backdropImage
                String plot = "No description available.";
                String dir = "N/A", writer = "N/A", stars = "N/A";
                Image scaledPoster = null;
                Image backdropImage = null;
                
                // Fetch TMDB mapping if needed
                Integer tmdbId = movie.getTmdbId();
                if (tmdbId == null || tmdbId <= 0) {
                    try {
                        String query = movie.getTitle() + (releaseYearStr != null ? " " + releaseYearStr : "");
                        java.util.List<com.movieticket.model.TmdbMovie> results = new com.movieticket.util.TmdbMovieService().searchMovies(query);
                        if (results != null && !results.isEmpty()) {
                            tmdbId = results.get(0).getTmdbId();
                            movie.setTmdbId(tmdbId);
                            movieDAO.updateTmdbMetadata(movie.getMovieId(), results.get(0));
                        }
                    } catch (Exception ignored) {}
                }

                boolean tmdbSuccess = false;
                if (tmdbId != null && tmdbId > 0) {
                    try {
                        com.movieticket.model.TmdbMovie fullTmdb = new com.movieticket.util.TmdbMovieService().getMovieDetails(tmdbId);
                        if (fullTmdb != null) {
                            plot = fullTmdb.getOverview() != null && !fullTmdb.getOverview().isBlank() ? fullTmdb.getOverview() : plot;
                            stars = fullTmdb.getCast() != null && !fullTmdb.getCast().isEmpty() ? fullTmdb.getCast().stream().map(c -> c.getName()).collect(java.util.stream.Collectors.joining(", ")) : stars;
                            dir = fullTmdb.getCrew() != null ? fullTmdb.getCrew().stream().filter(c -> "Director".equals(c.getJob())).map(c -> c.getName()).findFirst().orElse(dir) : dir;
                            
                            scaledPoster = com.movieticket.util.ImageLoader.loadMoviePoster(movie, "w342", 300, 450);
                            
                            if (movie.getTmdbBackdropPath() != null) {
                                backdropImage = com.movieticket.util.ImageLoader.loadTmdbImage(movie.getTmdbBackdropPath(), "w1280");
                            }
                            tmdbSuccess = true;
                        }
                    } catch (Exception ignored) {}
                }

                // OMDb Fallback
                if (!tmdbSuccess) {
                    try {
                        com.movieticket.util.OmdbService omdbService = new com.movieticket.util.OmdbService();
                        com.movieticket.model.OmdbMovie omdbInfo = null;

                        if (movie.getImdbId() != null && !movie.getImdbId().isBlank()) {
                            omdbInfo = omdbService.getMovieDetails(movie.getImdbId());
                        }

                        if (omdbInfo == null) {
                            java.util.List<com.movieticket.model.OmdbMovie> searchResults = omdbService.searchMovies(movie.getTitle());
                            if (!searchResults.isEmpty() && searchResults.get(0).getImdbId() != null) {
                                omdbInfo = omdbService.getMovieDetails(searchResults.get(0).getImdbId());
                            }
                        }

                        if (omdbInfo != null) {
                            plot = omdbInfo.getPlot() != null && !omdbInfo.getPlot().isBlank() ? omdbInfo.getPlot() : plot;
                            dir = omdbInfo.getDirector() != null && !omdbInfo.getDirector().isBlank() ? omdbInfo.getDirector() : dir;
                            stars = omdbInfo.getActors() != null && !omdbInfo.getActors().isBlank() ? omdbInfo.getActors() : stars;
                            writer = "N/A"; // OMDb returns writer, but we use actors for stars. Let's set writer if available.
                            
                            String posterUrl = (movie.getPosterUrl() != null && !movie.getPosterUrl().isBlank() && !"N/A".equalsIgnoreCase(movie.getPosterUrl())) ? movie.getPosterUrl() : omdbInfo.getPosterUrl();
                            if (posterUrl != null && !"N/A".equalsIgnoreCase(posterUrl)) {
                                scaledPoster = com.movieticket.util.ImageLoader.loadImage(posterUrl, 300, 450);
                            }
                        }
                    } catch (Exception ignored) {}
                }

                // If even OMDb fails to find a poster, check if we have a local one
                if (scaledPoster == null && movie.getPosterUrl() != null && !movie.getPosterUrl().isBlank() && !"N/A".equalsIgnoreCase(movie.getPosterUrl())) {
                    scaledPoster = com.movieticket.util.ImageLoader.loadImage(movie.getPosterUrl(), 300, 450);
                }

                result[0] = plot;
                result[1] = dir;
                result[2] = writer;
                result[3] = stars;
                result[4] = scaledPoster;
                result[5] = backdropImage;
                return result;
            }

            @Override
            protected void done() {
                if (selectedMovie!=movie || !view.isDisplayable() || UserSession.getInstance().getCurrentUser()!=currentUser) return;
                try {
                    Object[] result = get();
                    detailsView.setPlot((String) result[0]);
                    detailsView.setCastAndCrew((String) result[1], (String) result[2], (String) result[3]);
                    detailsView.setPoster((Image) result[4]);
                    
                    if (result[5] != null) {
                        detailsView.setBackdropImage((Image) result[5]);
                    } else {
                        detailsView.setBackdropImage(null);
                    }
                } catch (Exception ignored) {}
            }
        }.execute();

        // 7. Load shows asynchronously
        loadShowsForMovie(capturedMovieId);
        
        // 8. Load Similar Movies asynchronously
        detailsView.getSimilarMoviesGridPanel().removeAll();
        detailsView.getSimilarMoviesGridPanel().add(new JLabel(" Loading similar movies..."));
        detailsView.getSimilarMoviesGridPanel().revalidate();
        detailsView.getSimilarMoviesGridPanel().repaint();
        
        new SwingWorker<Page, Void>() {
            @Override protected Page doInBackground() throws Exception {
                return recommendationService.page(currentUser,Category.SIMILAR,movie);
            }
            @Override
            protected void done() {
                if (selectedMovie!=movie || !view.isDisplayable() || UserSession.getInstance().getCurrentUser()!=currentUser) return;
                try {
                    var page=get();
                    var similar=page.items().stream().map(com.movieticket.model.RecommendedMovie::getMovie).toList();
                    detailsView.getSimilarMoviesGridPanel().removeAll();
                    if (similar.isEmpty()) {
                        detailsView.getSimilarMoviesGridPanel().add(new JLabel(" No similar movies found."));
                    } else {
                        for (Movie simMovie : similar) {
                            com.movieticket.view.components.MovieCardPanel card = new com.movieticket.view.components.MovieCardPanel(simMovie,page.available().contains(simMovie.getMovieId()));
                            card.setOnClickAction(() -> handleMovieCardClick(simMovie));
                            card.setOnBookAction(() -> recommendationAction(simMovie,Action.BOOK));
                            detailsView.getSimilarMoviesGridPanel().add(card);
                        }
                    }
                    detailsView.getSimilarMoviesGridPanel().revalidate();
                    detailsView.getSimilarMoviesGridPanel().repaint();
                } catch (Exception failed) {
                    var grid=detailsView.getSimilarMoviesGridPanel();
                    grid.removeAll();
                    grid.add(new JLabel("Similar movies unavailable."));
                    grid.revalidate();
                    grid.repaint();
                }
            }
        }.execute();
    }

    private void handleWatchlistToggle() { changeSaved(Action.WATCHLIST); }
    private void handleFavoriteToggle() { changeSaved(Action.FAVORITE); }

    private void changeSaved(Action action) {
        Movie movie=selectedMovie;
        User owner=UserSession.getInstance().getCurrentUser();
        if (movie==null || owner==null || movie.getMovieId()<=0) return;
        var details=view.getMovieDetailsView();
        boolean favorite=action==Action.FAVORITE;
        var button=favorite ? details.getBtnFavorite() : details.getBtnWatchlist();
        button.setEnabled(false);
        view.getMovieListView().getBtnFavorite().setEnabled(false);
        new SwingWorker<Boolean,Void>() {
            @Override protected Boolean doInBackground() throws Exception {
                int id=movie.getMovieId();
                if (!toggle(owner,id,action)) throw new java.sql.SQLException("Save failed");
                return favorite ? favoriteDAO.isFavorited(owner.getUserId(),id) : watchlistDAO.isWatchlisted(owner.getUserId(),id);
            }
            @Override protected void done() {
                if (!view.isDisplayable() || UserSession.getInstance().getCurrentUser()!=owner) return;
                view.getMovieListView().getBtnFavorite().setEnabled(true);
                if (selectedMovie!=movie) return;
                button.setEnabled(true);
                try {
                    boolean saved=get();
                    if (favorite) details.setFavoriteState(saved);
                    else details.setWatchlistState(saved);
                    JOptionPane.showMessageDialog(view,(saved ? "Added to " : "Removed from ")+(favorite ? "Favorites" : "Watchlist"));
                } catch (Exception failed) {
                    JOptionPane.showMessageDialog(view,"Could not update saved movies. Try again.");
                }
            }
        }.execute();
    }

    private long showRequest;

    private void loadShowsForMovie(int movieId) {
        bindDetails();
        currentMovieShows=List.of();
        view.getShowSelectionView().getShowsContainer().removeAll();
        User owner=UserSession.getInstance().getCurrentUser();
        long request=++showRequest;
        new SwingWorker<java.util.List<Show>, Void>() {
            @Override
            protected java.util.List<Show> doInBackground() throws Exception {
                return new com.movieticket.dao.RecommendationDAO().bookableShows(movieId);
            }
            @Override
            protected void done() {
                if (request!=showRequest || UserSession.getInstance().getCurrentUser()!=owner ||
                        selectedMovie == null || selectedMovie.getMovieId() != movieId) return;
                try {
                    currentMovieShows = get();
                    updateShowFilterDropdowns(currentMovieShows);
                    populateShowsTable(currentMovieShows);

                    boolean isUpcoming = "UPCOMING".equalsIgnoreCase(selectedMovie.getStatusCalculated()) || selectedMovie.isUpcoming();
                    if (isUpcoming) {
                        view.getMovieDetailsView().getBtnBookTickets().setText("COMING SOON (TICKETS NOT OPEN)");
                        view.getMovieDetailsView().getBtnBookTickets().setEnabled(false);
                    } else if (currentMovieShows.isEmpty()) {
                        view.getMovieDetailsView().getBtnBookTickets().setText("NO SHOWTIMES AVAILABLE");
                        view.getMovieDetailsView().getBtnBookTickets().setEnabled(false);
                    } else {
                        view.getMovieDetailsView().getBtnBookTickets().setText("BOOK TICKETS");
                        view.getMovieDetailsView().getBtnBookTickets().setEnabled(true);
                    }
                } catch (Exception ex) {
                    currentMovieShows=List.of();
                    var container=view.getShowSelectionView().getShowsContainer();
                    container.removeAll();
                    container.add(new JLabel("Could not verify show availability. Please retry."));
                    container.revalidate();
                    container.repaint();
                    view.getMovieDetailsView().getBtnBookTickets().setText("SHOWTIMES UNAVAILABLE");
                    view.getMovieDetailsView().getBtnBookTickets().setEnabled(false);
                }
            }
        }.execute();
    }

    private void updateShowFilterDropdowns(List<Show> shows) {
        JComboBox<String> cityCombo = view.getShowSelectionView().getCityCombo();
        JComboBox<String> theatreCombo = view.getShowSelectionView().getTheatreCombo();
        JComboBox<String> dateCombo = view.getShowSelectionView().getDateCombo();

        cityCombo.removeAllItems();
        cityCombo.addItem("ALL CITIES");

        theatreCombo.removeAllItems();
        theatreCombo.addItem("ALL THEATRES");

        dateCombo.removeAllItems();
        dateCombo.addItem("ALL DATES");

        Set<String> uniqueCities = new LinkedHashSet<>();
        Set<Integer> uniqueTheatres = new LinkedHashSet<>();
        Set<String> uniqueDates = new LinkedHashSet<>();

        for (Show s : shows) {
            uniqueTheatres.add(s.getTheatreId());
            if (s.getShowDate() != null) {
                uniqueDates.add(s.getShowDate().toString());
            }
            if (theatreMap.containsKey(s.getTheatreId())) {
                String loc = theatreMap.get(s.getTheatreId()).getLocation();
                if (loc != null && !loc.trim().isEmpty()) {
                    uniqueCities.add(loc.trim());
                }
            }
        }

        for (String c : uniqueCities) {
            cityCombo.addItem(c);
        }

        for (int tid : uniqueTheatres) {
            String name = theatreMap.containsKey(tid) ? theatreMap.get(tid).getTheatreName() : "Theatre #" + tid;
            theatreCombo.addItem(tid + " - " + name);
        }

        for (String dateStr : uniqueDates) {
            dateCombo.addItem(dateStr);
        }
    }

    private void filterShowsTable() {
        if (currentMovieShows == null) return;

        String selectedCity = (String) view.getShowSelectionView().getCityCombo().getSelectedItem();
        String selectedTheatre = (String) view.getShowSelectionView().getTheatreCombo().getSelectedItem();
        String selectedDate = (String) view.getShowSelectionView().getDateCombo().getSelectedItem();

        List<Show> filtered = new ArrayList<>();

        for (Show s : currentMovieShows) {
            boolean matchCity = true;
            if (selectedCity != null && !selectedCity.startsWith("ALL")) {
                if (theatreMap.containsKey(s.getTheatreId())) {
                    String loc = theatreMap.get(s.getTheatreId()).getLocation();
                    matchCity = loc != null && loc.trim().equalsIgnoreCase(selectedCity);
                } else {
                    matchCity = false;
                }
            }

            boolean matchTheatre = true;
            if (selectedTheatre != null && !selectedTheatre.startsWith("ALL")) {
                try {
                    int tid = Integer.parseInt(selectedTheatre.split(" - ")[0].trim());
                    matchTheatre = (s.getTheatreId() == tid);
                } catch (Exception ignored) {}
            }

            boolean matchDate = true;
            if (selectedDate != null && !selectedDate.startsWith("ALL")) {
                matchDate = s.getShowDate() != null && s.getShowDate().toString().equals(selectedDate);
            }

            if (matchCity && matchTheatre && matchDate) {
                filtered.add(s);
            }
        }

        populateShowsTable(filtered);
    }

    private void populateShowsTable(List<Show> shows) {
        JPanel container = view.getShowSelectionView().getShowsContainer();
        container.removeAll();
        
        if (shows.isEmpty()) {
            JLabel emptyLbl = new JLabel("No shows currently available.");
            emptyLbl.setForeground(com.movieticket.util.CineBookTheme.DANGER_COLOR);
            emptyLbl.setFont(com.movieticket.util.ThemeManager.getFont(java.awt.Font.ITALIC, 16));
            container.add(emptyLbl);
            container.revalidate();
            container.repaint();
            return;
        }

        // Group shows by Theatre
        Map<Integer, List<Show>> showsByTheatre = new LinkedHashMap<>();
        for (Show s : shows) {
            showsByTheatre.computeIfAbsent(s.getTheatreId(), k -> new ArrayList<>()).add(s);
        }

        for (Map.Entry<Integer, List<Show>> entry : showsByTheatre.entrySet()) {
            int tid = entry.getKey();
            List<Show> theatreShows = entry.getValue();
            
            String theatreName = theatreMap.containsKey(tid) ? theatreMap.get(tid).getTheatreName() : "Theatre #" + tid;
            
            com.movieticket.view.components.GlassCardPanel tCard = new com.movieticket.view.components.GlassCardPanel();
            tCard.setLayout(new BoxLayout(tCard, BoxLayout.Y_AXIS));
            tCard.setTopAccent(com.movieticket.util.CineBookTheme.ACCENT_CYAN, 3);
            tCard.setBorder(javax.swing.BorderFactory.createEmptyBorder(20, 24, 20, 24));
            tCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 200));
            
            JLabel tNameLbl = new JLabel(theatreName);
            tNameLbl.setFont(com.movieticket.util.ThemeManager.getFont(java.awt.Font.BOLD, 20));
            tNameLbl.setForeground(com.movieticket.util.CineBookTheme.TEXT_PRIMARY);
            tCard.add(tNameLbl);
            tCard.add(Box.createVerticalStrut(10));
            
            // Group by Screen inside theatre
            Map<String, List<Show>> showsByScreen = new LinkedHashMap<>();
            for (Show s : theatreShows) {
                String screen = s.getScreenNumber() != null ? s.getScreenNumber() : "Screen 1";
                showsByScreen.computeIfAbsent(screen, k -> new ArrayList<>()).add(s);
            }
            
            for (Map.Entry<String, List<Show>> sEntry : showsByScreen.entrySet()) {
                String screenName = sEntry.getKey();
                
                JPanel screenRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 15, 10));
                screenRow.setOpaque(false);
                
                JLabel screenLbl = new JLabel(screenName + "  ");
                screenLbl.setFont(com.movieticket.util.ThemeManager.getFont(java.awt.Font.BOLD, 14));
                screenLbl.setForeground(com.movieticket.util.CineBookTheme.TEXT_MUTED);
                screenRow.add(screenLbl);
                
                for (Show show : sEntry.getValue()) {
                    String timeStr = show.getShowTime() != null ? show.getShowTime().toString() : "00:00";
                    JButton timeBtn = new JButton(timeStr);
                    com.movieticket.util.ThemeManager.styleSecondaryButton(timeBtn);
                    timeBtn.setPreferredSize(new Dimension(100, 36));
                    timeBtn.addActionListener(e -> handleStartBookingFromShow(show));
                    screenRow.add(timeBtn);
                }
                
                tCard.add(screenRow);
            }
            
            container.add(tCard);
            container.add(Box.createVerticalStrut(20));
        }
        
        container.revalidate();
        container.repaint();
    }

    private void handleRefresh() {
        JButton refreshBtn = view.getMovieListView().getRefreshButton();
        if (!refreshBtn.isEnabled()) return;
        refreshBtn.setEnabled(false);
        refreshBtn.setText(" Syncing...");
        view.getHeaderSearchField().setText("");
        if (view.getMovieListView().getSearchField() != null) {
            view.getMovieListView().getSearchField().setText("");
        }
        view.getMovieListView().getGenreFilterCombo().setSelectedIndex(0);
        view.getMovieListView().getLanguageFilterCombo().setSelectedIndex(0);
        view.getMovieListView().showSearchResults(false);
        selectedMovie = null;

        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                initTheatreCache();
                com.movieticket.util.DatabaseSeeder.syncLiveMoviesFromTmdb(null, null);
                return null;
            }
            @Override
            protected void done() {
                if (!active()) return;
                refreshBtn.setEnabled(true);
                refreshBtn.setText(" Refresh Latest");
                loadMovies();
            }
        }.execute();
    }

    private void handleLogout() {
        int confirm = JOptionPane.showConfirmDialog(view,
                "Are you sure you want to logout?",
                "Confirm Logout", JOptionPane.YES_NO_OPTION);

        if (confirm == JOptionPane.YES_OPTION) {
            close();
            UserSession.getInstance().clearSession();
            view.dispose();

            AuthenticationController authController = new AuthenticationController(new UserDAO());
            authController.startApplication();
        }
    }

    private void handleProfileClick() {
        User current = UserSession.getInstance().getCurrentUser();
        if (current != null) {
            String profileInfo = "Username: " + current.getUsername() + "\n" +
                                 "Role: " + current.getRole();
            JOptionPane.showMessageDialog(view, profileInfo, "User Profile", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    private void handleNotificationBellClick() {
        User currentUser = UserSession.getInstance().getCurrentUser();
        if (currentUser != null) {
            notificationController.openNotificationDialog(view, currentUser.getUserId(), this::updateNotificationBadge);
        }
    }

    public void updateNotificationBadge() {
        User currentUser = UserSession.getInstance().getCurrentUser();
        if (currentUser != null) {
            notificationController.updateUnreadBadgeCount(currentUser.getUserId(), count -> { if (active()) view.setUnreadNotificationCount(count); });
        }
    }
}

