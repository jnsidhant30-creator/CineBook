package com.movieticket.view;

import com.movieticket.model.Movie;
import com.movieticket.model.RecommendedMovie;
import com.movieticket.model.RecommendationData.*;
import com.movieticket.service.AiConciergeService;
import com.movieticket.util.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.concurrent.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** One category at a time. Only poster work runs on the image pool. */
public class RecommendationView extends JPanel {
    public enum Action { DETAILS, BOOK, FAVORITE, WATCHLIST }
    private final JComboBox<Category> categories = new JComboBox<>(new Category[]{
            Category.FOR_YOU,Category.LIKED,Category.TRENDING,Category.TOP,Category.NEW,
            Category.AVAILABLE,Category.EXPLORE,Category.SOON});
    private final JButton more = new JButton("Show More");
    private final JButton refresh = new JButton("Refresh");
    private final JLabel status = new JLabel("Choose a collection");
    private final GridLayout layout = new GridLayout(0,1,14,14);
    private final JPanel cards = new JPanel(layout) {
        @Override public Dimension getPreferredSize() {
            Dimension d=super.getPreferredSize();
            if (getParent() instanceof JViewport viewport && viewport.getWidth()>0) d.width=viewport.getWidth();
            return d;
        }
    };
    private final JScrollPane scroll = new JScrollPane(cards, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
            JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    private final ThreadPoolExecutor images = new ThreadPoolExecutor(3,3,20,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(16),Thread.ofPlatform().daemon().name("recommendation-poster-",0).factory(),
            new ThreadPoolExecutor.DiscardOldestPolicy());
    private BiConsumer<Movie,Action> action;
    private Page page;
    private boolean busy;

    public RecommendationView(Window owner) {
        super(new BorderLayout(0,12));
        images.allowCoreThreadTimeOut(true);
        setBorder(new EmptyBorder(16,18,12,14));
        var header=new JPanel(new BorderLayout(12,10));
        header.setOpaque(false);
        ThemeManager.styleComboBox(categories);
        categories.setFont(ThemeManager.getFont(Font.BOLD,16));
        refresh.setFont(ThemeManager.getLabelFont());
        header.add(categories,BorderLayout.CENTER);
        header.add(refresh,BorderLayout.EAST);
        header.add(status,BorderLayout.SOUTH);
        add(header,BorderLayout.NORTH);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        scroll.getViewport().addChangeListener(e -> {
            int columns=Math.clamp(scroll.getViewport().getWidth()/440,1,3);
            if (layout.getColumns()!=columns) {
                layout.setColumns(columns);
                cards.revalidate();
            }
        });
        add(scroll,BorderLayout.CENTER);
        more.setVisible(false);
        more.addActionListener(e -> appendCards());
        add(more,BorderLayout.SOUTH);
        palette();
    }

    private void palette() {
        setBackground(CineBookTheme.BG_PRIMARY);
        cards.setBackground(CineBookTheme.BG_PRIMARY);
        scroll.getViewport().setBackground(CineBookTheme.BG_PRIMARY);
        status.setForeground(CineBookTheme.TEXT_SECONDARY);
    }

    @Override public void updateUI() {
        super.updateUI();
        if (cards!=null) SwingUtilities.invokeLater(() -> {
            palette();
            if (page!=null && !busy) display(page);
        });
    }

    public void bind(Consumer<Boolean> load, BiConsumer<Movie,Action> action) {
        this.action=action;
        refresh.addActionListener(e -> load.accept(true));
        categories.addActionListener(e -> load.accept(false));
    }

    public Category category() { return (Category)categories.getSelectedItem(); }
    public boolean busy() { return busy; }

    private void reset(String message, boolean working) {
        page=null;
        more.setVisible(false);
        busy=working;
        categories.setEnabled(!working);
        refresh.setEnabled(!working);
        status.setText(message);
        images.getQueue().clear();
        cards.removeAll();
        cards.revalidate();
        cards.repaint();
    }

    public void showLoading() { reset("Finding recommendations...",true); }
    public void failed() { reset("Could not load recommendations. Check your connection and refresh.",false); }
    public void close() { reset("",false); images.shutdownNow(); }

    public void display(Page result) {
        String message=result.offline() ? "Cached catalog only. Live availability cannot be confirmed."
                : result.items().isEmpty() && category()==Category.AVAILABLE ? "No upcoming shows with free seats. Explore other movies above."
                : result.items().isEmpty() ? (category()==Category.LIKED ? "Save a favorite or watchlist movie for similar picks."
                : "No matching movies yet. Try another collection.")
                : category()==Category.TRENDING ? "Recent CineBook bookings and saved TMDB popularity"
                : category()==Category.NEW ? "Released in the last 90 days"
                : category()==Category.TOP ? "At least 50 votes where counts are available"
                : result.available().isEmpty() ? "Catalog picks • No upcoming shows with free seats"
                : "Book Now appears for movies with upcoming shows and free seats";
        reset(message,false);
        page=result;
        appendCards();
        scroll.getViewport().setViewPosition(new Point(0,0));
    }

    private void appendCards() {
        if (page==null) return;
        int end=Math.min(page.items().size(),cards.getComponentCount()+4);
        for (int i=cards.getComponentCount();i<end;i++) cards.add(card(page.items().get(i),page));
        more.setVisible(end<page.items().size());
        cards.revalidate();
        cards.repaint();
    }

    private JComponent line(String text, int size, int style, Color color) {
        Font font=ThemeManager.getFont(style,size);
        if (getFontMetrics(font).stringWidth(text)<=240) {
            JLabel label=new JLabel();
            label.putClientProperty("html.disable",Boolean.TRUE);
            label.setText(text);
            label.setFont(font);
            label.setForeground(color);
            return label;
        }
        JTextArea field=new JTextArea(text) {
            // A read-only card must not scroll the viewport to its caret during layout.
            @Override public void scrollRectToVisible(Rectangle rect) {}
        };
        field.setEditable(false);
        field.setFocusable(false);
        field.setLineWrap(true);
        field.setWrapStyleWord(true);
        field.setOpaque(false);
        field.setBorder(null);
        field.setFont(font);
        field.setForeground(color);
        field.setSize(240,1);
        return field;
    }

    private JPanel card(RecommendedMovie pick, Page result) {
        Movie m=pick.getMovie();
        int id=m.getMovieId();
        JPanel panel=new JPanel(new BorderLayout(14,8));
        panel.setBorder(new EmptyBorder(14,14,14,14));
        panel.setBackground(CineBookTheme.BG_CARD);
        JLabel poster=new JLabel("CineBook",SwingConstants.CENTER);
        poster.setPreferredSize(new Dimension(104,156));
        poster.setForeground(CineBookTheme.TEXT_SECONDARY);
        panel.add(poster,BorderLayout.WEST);
        JPanel body=new JPanel(new BorderLayout(0,10));
        body.setOpaque(false);
        JPanel facts=new JPanel(new BorderLayout(0,6));
        facts.setOpaque(false);
        facts.add(line(m.getTitle(),17,Font.BOLD,CineBookTheme.TEXT_PRIMARY),BorderLayout.NORTH);
        facts.add(line(AiConciergeService.summary(m),13,Font.PLAIN,CineBookTheme.TEXT_SECONDARY),BorderLayout.CENTER);
        facts.add(line(pick.getReason(),13,Font.BOLD,CineBookTheme.TEXT_PRIMARY),BorderLayout.SOUTH);
        body.add(facts,BorderLayout.CENTER);
        JPanel buttons=new JPanel(new GridLayout(0,2,6,6));
        buttons.setOpaque(false);
        button(buttons,"View Details",m,Action.DETAILS);
        if (!result.offline()) {
            if (result.available().contains(id)) button(buttons,"Book Now",m,Action.BOOK);
            button(buttons,result.profile().contains(id,Kind.FAVORITE) ? "Unfavorite" : "Favorite",m,Action.FAVORITE);
            button(buttons,result.profile().contains(id,Kind.WATCHLIST) ? "Remove saved" : "+ Watchlist",m,Action.WATCHLIST);
        }
        body.add(buttons,BorderLayout.SOUTH);
        panel.add(body,BorderLayout.CENTER);
        images.execute(() -> {
            String url=m.getPosterUrl(), path=m.getTmdbPosterPath();
            if (path!=null && path.matches("/[a-zA-Z0-9_-]+\\.(jpg|png|webp)"))
                url="https://image.tmdb.org/t/p/w154"+path;
            if (url==null || !url.matches("https://(image\\.tmdb\\.org|m\\.media-amazon\\.com)/[\\w./@_-]+")) return;
            Image image=ImageLoader.loadImage(url,104,156);
            if (image!=null) SwingUtilities.invokeLater(() -> {
                if (panel.getParent()==cards) { poster.setText(""); poster.setIcon(new ImageIcon(image)); }
            });
        });
        return panel;
    }

    private void button(JPanel buttons, String label, Movie m, Action type) {
        JButton b=new JButton(label);
        b.setMargin(new Insets(6,4,6,4));
        b.setFont(ThemeManager.getFont(Font.BOLD,12));
        if (type==Action.BOOK) {
            b.setBackground(CineBookTheme.ACCENT_PURPLE);
            b.setForeground(Color.WHITE);
        }
        b.addActionListener(e -> { if (!busy && action!=null) action.accept(m,type); });
        buttons.add(b);
    }
}
