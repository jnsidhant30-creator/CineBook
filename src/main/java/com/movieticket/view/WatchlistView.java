package com.movieticket.view;

import com.movieticket.dao.WatchlistDAO;
import com.movieticket.model.Movie;
import com.movieticket.util.UserSession;
import com.movieticket.util.CineBookTheme;
import com.movieticket.util.ThemeManager;
import com.movieticket.view.components.GlassCardPanel;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.kordamp.ikonli.swing.FontIcon;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.List;
import java.util.function.Consumer;

/**
 * WatchlistView.java — User Watchlist / Favorites Management View.
 * Displays user's watchlisted movies with options to book or remove.
 */
public class WatchlistView extends JPanel {

    private long request;
    private JPanel gridPanel;
    private JLabel emptyNoticeLabel;
    private Consumer<Movie> onBookMovieCallback;

    public WatchlistView() {
        setLayout(new BorderLayout(14, 14));
        setOpaque(false);
        setBorder(new EmptyBorder(18, 22, 18, 22));

        initComponents();
    }

    public void setOnBookMovieCallback(Consumer<Movie> callback) {
        this.onBookMovieCallback = callback;
    }

    private void initComponents() {
        // 1. Header Bar
        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setOpaque(false);

        JLabel titleLabel = new JLabel("MY WATCHLIST & FAVORITES", FontIcon.of(FontAwesomeSolid.HEART, 22, CineBookTheme.DANGER_COLOR), SwingConstants.LEFT);
        titleLabel.setFont(ThemeManager.getPageTitleFont());
        titleLabel.setForeground(CineBookTheme.TEXT_PRIMARY);
        titleLabel.setIconTextGap(10);
        headerPanel.add(titleLabel, BorderLayout.WEST);

        add(headerPanel, BorderLayout.NORTH);

        // 2. Center Content: Scrollable Grid
        gridPanel = new JPanel(new GridLayout(0, 3, 16, 16));
        gridPanel.setOpaque(false);

        JScrollPane scrollPane = new JScrollPane(gridPanel);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.getViewport().setBackground(CineBookTheme.BG_PRIMARY);
        add(scrollPane, BorderLayout.CENTER);

        // Empty state notice
        emptyNoticeLabel = new JLabel("<html><div style='text-align: center;'><b>Your Watchlist is empty.</b><br><font color='#94A3B8'>Browse movies and click 'Add to Watchlist' to save your favorites here!</font></div></html>", SwingConstants.CENTER);
        emptyNoticeLabel.setFont(ThemeManager.getSectionHeaderFont());
        emptyNoticeLabel.setForeground(CineBookTheme.TEXT_MUTED);
    }

    public void loadWatchlist(int userId) {
        var owner=UserSession.getInstance().getCurrentUser();
        long current=++request;
        gridPanel.removeAll();
        if (owner==null || owner.getUserId()!=userId) { renderEmptyState(); return; }
        gridPanel.setLayout(new BorderLayout());
        gridPanel.add(new JLabel("Loading saved movies..."));
        gridPanel.revalidate();
        gridPanel.repaint();
        new SwingWorker<List<Movie>,Void>() {
            private java.util.Set<Integer> available;
            @Override protected List<Movie> doInBackground() throws Exception {
                var list=new WatchlistDAO().getUserWatchlist(userId);
                available=com.movieticket.util.RecommendationService.SHARED.available(owner);
                return list;
            }
            @Override protected void done() {
                if (current!=request || owner!=UserSession.getInstance().getCurrentUser()) return;
                gridPanel.removeAll();
                try {
                    var list=get();
                    if (list.isEmpty()) { renderEmptyState(); return; }
                    gridPanel.setLayout(new GridLayout(0,3,16,16));
                    for (Movie m:list) gridPanel.add(createWatchlistMovieCard(userId,m,available.contains(m.getMovieId())));
                } catch (Exception failure) {
                    gridPanel.add(new JLabel("Could not load saved movies. Try again."));
                }
                gridPanel.revalidate();
                gridPanel.repaint();
            }
        }.execute();
    }

    private void renderEmptyState() {
        gridPanel.removeAll();
        gridPanel.setLayout(new BorderLayout());
        gridPanel.add(emptyNoticeLabel, BorderLayout.CENTER);
        gridPanel.revalidate();
        gridPanel.repaint();
    }

    private JPanel createWatchlistMovieCard(int userId, Movie m, boolean bookable) {
        GlassCardPanel card = new GlassCardPanel(new BorderLayout(10, 10));
        card.setTopAccent(CineBookTheme.DANGER_COLOR, 3);
        card.setBorder(new EmptyBorder(14, 16, 14, 16));
        card.setPreferredSize(new Dimension(280, 200));

        // Header Title + Rating Badge
        JPanel topBox = new JPanel(new BorderLayout());
        topBox.setOpaque(false);

        JLabel titleLbl = new JLabel(m.getTitle() != null ? m.getTitle().toUpperCase() : "MOVIE");
        titleLbl.setFont(ThemeManager.getHeadingFont(Font.BOLD, 16));
        titleLbl.setForeground(CineBookTheme.TEXT_PRIMARY);

        JLabel ratingLbl = new JLabel("★ " + (m.getRating() != null ? m.getRating().toString() : "N/A"));
        ratingLbl.setFont(ThemeManager.getFont(Font.BOLD, 12));
        ratingLbl.setForeground(CineBookTheme.ACCENT_GOLD);

        topBox.add(titleLbl, BorderLayout.WEST);
        topBox.add(ratingLbl, BorderLayout.EAST);
        card.add(topBox, BorderLayout.NORTH);

        // Body Details
        JPanel bodyGrid = new JPanel(new GridLayout(3, 1, 4, 4));
        bodyGrid.setOpaque(false);

        JLabel genreLbl = new JLabel("Genre: " + (m.getGenre() != null ? m.getGenre() : "—"));
        genreLbl.setFont(ThemeManager.getBodyFont());
        genreLbl.setForeground(CineBookTheme.ACCENT_CYAN);

        JLabel langLbl = new JLabel("Language: " + (m.getLanguage() != null ? m.getLanguage() : "—"));
        langLbl.setFont(ThemeManager.getBodyFont());
        langLbl.setForeground(CineBookTheme.TEXT_MUTED);

        JLabel durLbl = new JLabel("Duration: " + m.getDuration() + " mins");
        durLbl.setFont(ThemeManager.getBodyFont());
        durLbl.setForeground(CineBookTheme.TEXT_MUTED);

        bodyGrid.add(genreLbl);
        bodyGrid.add(langLbl);
        bodyGrid.add(durLbl);
        card.add(bodyGrid, BorderLayout.CENTER);

        // Action Row: Book Now & Remove
        JPanel btnRow = new JPanel(new GridLayout(1, 2, 8, 0));
        btnRow.setOpaque(false);

        JButton btnBook = new JButton("BOOK NOW");
        ThemeManager.stylePrimaryButton(btnBook);
        btnBook.setFont(ThemeManager.getFont(Font.BOLD, 11));
        btnBook.addActionListener(e -> {
            if (onBookMovieCallback != null) {
                onBookMovieCallback.accept(m);
            }
        });

        JButton btnRemove = new JButton("Remove");
        ThemeManager.styleSecondaryButton(btnRemove);
        btnRemove.setFont(ThemeManager.getFont(Font.BOLD, 11));
        btnRemove.addActionListener(e -> {
            var owner=UserSession.getInstance().getCurrentUser();
            if (owner==null || owner.getUserId()!=userId) return;
            btnRemove.setEnabled(false);
            new SwingWorker<Boolean,Void>() {
                @Override protected Boolean doInBackground() {
                    return owner==UserSession.getInstance().getCurrentUser()
                            && new WatchlistDAO().removeFromWatchlist(userId,m.getMovieId());
                }
                @Override protected void done() {
                    if (owner!=UserSession.getInstance().getCurrentUser()) return;
                    try {
                        if (get()) { loadWatchlist(userId); return; }
                    } catch (Exception failure) { /* Offer the same retry for a failed update. */ }
                    btnRemove.setText("Retry removal");
                    btnRemove.setEnabled(true);
                }
            }.execute();
        });

        if (bookable) btnRow.add(btnBook);
        btnRow.add(btnRemove);
        card.add(btnRow, BorderLayout.SOUTH);

        return card;
    }
}
