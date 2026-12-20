package com.movieticket.view;

import com.movieticket.model.Movie;
import com.movieticket.service.AiConciergeService;
import com.movieticket.util.*;
import com.movieticket.view.components.ResponsiveGridPanel;
import com.movieticket.view.components.WrapLayout;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.kordamp.ikonli.swing.FontIcon;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.text.DefaultCaret;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.*;

/** Plain text only. The only actionable content is a local Movie object. */
public class MovieAssistantView extends JPanel {
    private final JTextField input = new JTextField() {
        @Override public void updateUI() {
            super.updateUI();
            setBackground(CineBookTheme.BG_INPUT);
            setForeground(CineBookTheme.TEXT_PRIMARY);
            setCaretColor(CineBookTheme.TEXT_PRIMARY);
        }
    };
    private final JButton send = new JButton("Send");
    private final JButton clear = new JButton("Clear chat");
    private final JButton stop = new JButton("Stop");
    private final JButton retry = new JButton("Retry");
    private final JLabel status = new JLabel();
    private final ResponsiveGridPanel feed = new ResponsiveGridPanel(null);
    private final JScrollPane scroll = new JScrollPane(feed, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
            JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    private final JPanel suggestions = panel(new WrapLayout(FlowLayout.LEADING, 6, 4));
    private final ThreadPoolExecutor images = new ThreadPoolExecutor(0, 2, 15, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(8), Thread.ofPlatform().daemon().name("chat-poster-",0).factory(),
            (task, pool) -> { if (task instanceof Future<?> future) future.cancel(false); });
    private final List<Future<?>> posters = new java.util.ArrayList<>();
    private Consumer<Movie> details, book;
    private BiConsumer<Movie,String> trailer;

    public MovieAssistantView() {
        super(new BorderLayout(0,10));
        setBorder(new EmptyBorder(18,22,16,22));
        JPanel head = panel(new BorderLayout(10,0));
        JLabel title = new JLabel("CineBook AI Assistant");
        title.setFont(ThemeManager.getFont(Font.BOLD, 22));
        title.setIcon(FontIcon.of(FontAwesomeSolid.ROBOT, 21, CineBookTheme.ACCENT_PURPLE));
        title.setIconTextGap(10);
        head.add(title);
        head.add(clear, BorderLayout.EAST);
        add(head, BorderLayout.NORTH);

        feed.setLayout(new BoxLayout(feed, BoxLayout.Y_AXIS));
        feed.setBorder(new EmptyBorder(4,4,4,4));
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) {
                for (Component c : feed.getComponents()) c.invalidate();
                feed.revalidate();
            }
        });
        add(scroll);
        for (String prompt : List.of("Suggest an action movie", "Shows today", "My CinePoints", "Active coupons", "How to book?")) {
            JButton button = new JButton(prompt);
            button.addActionListener(e -> { if (send.isEnabled()) { input.setText(prompt); input.postActionEvent(); } });
            suggestions.add(button);
        }
        JPanel bottom = panel(new BorderLayout(0,6));
        JPanel bar = panel(new BorderLayout());
        JPanel controls = panel(new FlowLayout(FlowLayout.RIGHT,4,0));
        controls.add(stop);
        controls.add(retry);
        bar.add(status);
        bar.add(controls,BorderLayout.EAST);
        bottom.add(bar,BorderLayout.NORTH);
        JPanel compose = panel(new BorderLayout(10,0));
        input.setFont(new Font(Font.DIALOG,Font.PLAIN,15));
        input.setPreferredSize(new Dimension(0,43));
        input.putClientProperty("JTextField.placeholderText","Ask about movies, tickets or rewards...");
        send.setIcon(FontIcon.of(FontAwesomeSolid.PAPER_PLANE,14,Color.WHITE));
        ThemeManager.stylePrimaryButton(send);
        send.setForeground(Color.WHITE);
        compose.add(input);
        compose.add(send,BorderLayout.EAST);
        bottom.add(compose);
        add(bottom,BorderLayout.SOUTH);
        clearChat();
    }

    @Override public void updateUI() {
        super.updateUI();
        setBackground(CineBookTheme.BG_PRIMARY);
    }

    public void onMovie(Consumer<Movie> details, BiConsumer<Movie,String> trailer, Consumer<Movie> book) {
        this.details = details;
        this.trailer = trailer;
        this.book = book;
    }

    private static JPanel panel(LayoutManager layout) {
        JPanel p = new JPanel(layout);
        p.setOpaque(false);
        return p;
    }

    private JTextArea text(String value, int size, boolean bold) {
        JTextArea area = new JTextArea(value) {
            @Override public Dimension getPreferredSize() {
                int width = Math.max(120, Math.min(850, scroll.getViewport().getWidth() - 100));
                if (getWidth() > 0) width = Math.min(width, getWidth());
                var root = getUI().getRootView(this);
                root.setSize(width, Integer.MAX_VALUE);
                return new Dimension(width, (int)Math.ceil(root.getPreferredSpan(javax.swing.text.View.Y_AXIS)) + 5);
            }
        };
        area.setEditable(false);
        area.setOpaque(false);
        area.setBorder(null);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(new Font(Font.DIALOG, bold ? Font.BOLD : Font.PLAIN, size));
        ((DefaultCaret)area.getCaret()).setUpdatePolicy(DefaultCaret.NEVER_UPDATE);
        return area;
    }

    private JPanel bubble(boolean user) {
        JPanel bubble = new JPanel(new BorderLayout(12,6)) {
            @Override public void updateUI() {
                super.updateUI();
                setBackground(user ? CineBookTheme.BG_CARD_HOVER : CineBookTheme.BG_CARD);
            }
            @Override public Dimension getMaximumSize() {
                return new Dimension(user ? 640 : 900, getPreferredSize().height);
            }
        };
        bubble.setAlignmentX(user ? RIGHT_ALIGNMENT : LEFT_ALIGNMENT);
        bubble.setBorder(new EmptyBorder(12,16,12,16));
        return bubble;
    }

    private void addRow(JPanel card, boolean right) {
        JPanel row = new JPanel(null) {
            private int width() { return Math.max(180, Math.min(right ? 640 : 900, scroll.getViewport().getWidth()-16)); }
            @Override public Dimension getPreferredSize() {
                card.setSize(width(), card.getHeight());
                card.doLayout();
                return new Dimension(width(), card.getPreferredSize().height+10);
            }
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE,getPreferredSize().height); }
            @Override public void doLayout() {
                card.setBounds(right ? Math.max(0,getWidth()-width()) : 0,0,width(),getHeight()-10);
                card.doLayout();
            }
        };
        row.setOpaque(false);
        row.add(card);
        feed.add(row);
        while (feed.getComponentCount() > 30) feed.remove(0);
        feed.revalidate();
        feed.repaint();
        SwingUtilities.invokeLater(() -> {
            JScrollBar bar = scroll.getVerticalScrollBar();
            bar.setValue(bar.getMaximum());
        });
    }

    public void appendMessage(String sender, String message) {
        appendMessage(sender, message, message);
    }

    private void appendMessage(String sender, String message, String clipboard) {
        boolean user = "You".equals(sender);
        if (suggestions.getParent() != null) {
            suggestions.getParent().remove(suggestions);
            feed.removeAll();
        }
        JPanel bubble = bubble(user);
        JPanel top = panel(new BorderLayout());
        JLabel name = new JLabel(sender);
        name.setFont(ThemeManager.getFont(Font.BOLD,13));
        top.add(name);
        if (!user) {
            JButton copy = new JButton("Copy");
            copy.addActionListener(e -> {
                try {
                    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(clipboard), null);
                    copy.setText("Copied");
                } catch (IllegalStateException | SecurityException ex) { copy.setText("Clipboard busy"); }
            });
            top.add(copy, BorderLayout.EAST);
        }
        bubble.add(top,BorderLayout.NORTH);
        bubble.add(text(message,15,false));
        addRow(bubble,user);
    }

    public void display(AiConciergeService.Answer answer) {
        StringBuilder copy = new StringBuilder(answer.text());
        for (Movie m : answer.movies()) copy.append("\n").append(m.getTitle()).append(" • ").append(AiConciergeService.summary(m));
        appendMessage("CineBook", answer.text(), copy.toString());
        showMovies(answer.movies(),answer.trailer(),answer.available());
        finish(answer.status(),answer.retry());
    }

    public void showMovies(List<Movie> movies, String key) {
        showMovies(movies,key,java.util.Set.of());
    }

    private void showMovies(List<Movie> movies, String key, java.util.Set<Integer> available) {
        posters.removeIf(Future::isDone);
        for (Movie movie : movies) {
            JPanel card = bubble(false);
            JLabel image = new JLabel(FontIcon.of(FontAwesomeSolid.FILM,24,CineBookTheme.ACCENT_PURPLE));
            image.setPreferredSize(new Dimension(64,96));
            card.add(image,BorderLayout.WEST);
            JPanel body = panel(new BorderLayout(0,4));
            body.add(text(movie.getTitle(),16,true),BorderLayout.NORTH);
            body.add(text(AiConciergeService.summary(movie),13,false));
            JPanel actions = panel(new WrapLayout(FlowLayout.LEADING,4,2));
            JButton more = new JButton("View Movie Details");
            more.addActionListener(e -> details.accept(movie));
            JButton play = new JButton("Watch Trailer");
            play.addActionListener(e -> trailer.accept(movie,key));
            JButton tickets = new JButton("Book Now");
            tickets.setEnabled(!movie.isUpcoming());
            tickets.addActionListener(e -> book.accept(movie));
            actions.add(more);
            actions.add(play);
            if (available.contains(movie.getMovieId())) actions.add(tickets);
            body.add(actions,BorderLayout.SOUTH);
            card.add(body);
            addRow(card,false);
            posters.add(images.submit(() -> {
                String path = movie.getTmdbPosterPath();
                String url = movie.getPosterUrl();
                if (path != null && path.matches("/[a-zA-Z0-9_-]+\\.(jpg|png|webp)"))
                    url = "https://image.tmdb.org/t/p/w154" + path;
                if (url == null || !url.matches("https://(image\\.tmdb\\.org|m\\.media-amazon\\.com)/[\\w./@_-]+")) return;
                Image poster = ImageLoader.loadImage(url,64,96);
                if (poster != null && !Thread.currentThread().isInterrupted()) SwingUtilities.invokeLater(() -> {
                    if (SwingUtilities.isDescendingFrom(image,feed)) image.setIcon(new ImageIcon(poster));
                });
            }));
        }
    }

    public void clearChat() {
        posters.forEach(f -> f.cancel(true));
        posters.clear();
        images.purge();
        feed.removeAll();
        input.setText("");
        JPanel welcome = bubble(false);
        welcome.add(text("What would you like to watch?",21,true),BorderLayout.NORTH);
        welcome.add(text("Search the catalog in English, Hindi or Hinglish. I can check shows and rewards. Only you can confirm a booking.",15,false));
        welcome.add(suggestions,BorderLayout.SOUTH);
        addRow(welcome,false);
        finish("CineBook • Local ready",false);
    }

    public void loading() {
        send.setEnabled(false);
        stop.setVisible(true);
        retry.setVisible(false);
        status.setText("Checking CineBook...");
    }

    public void finish(String message, boolean failed) {
        send.setEnabled(true);
        stop.setVisible(false);
        retry.setVisible(failed);
        status.setText(message);
    }

    public void close() {
        clearChat();
        images.shutdownNow();
    }

    public JButton getAskButton() { return send; }
    public JButton getClearButton() { return clear; }
    public JButton getStopButton() { return stop; }
    public JButton getRetryButton() { return retry; }
    public JTextField getInputField() { return input; }
    public String getStatus() { return status.getText(); }
}
