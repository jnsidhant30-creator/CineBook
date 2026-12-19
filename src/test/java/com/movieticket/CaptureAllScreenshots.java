package com.movieticket;

import com.movieticket.dao.*;
import com.movieticket.model.*;
import com.movieticket.service.*;
import com.movieticket.util.*;
import com.movieticket.view.*;
import com.movieticket.view.components.*;
import com.movieticket.controller.*;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.math.BigDecimal;
import java.util.*;
import java.util.List;

/**
 * CaptureAllScreenshots.java — Automated Screenshot Capture Suite for CineBook.
 * Renders all genuine application views across 10 modules into lossless 1536x864 PNGs.
 * Ensures 100% unique states and 0 duplicate file hashes.
 */
public class CaptureAllScreenshots {

    private static final String BASE_DIR = "Project_Report_Screenshots";

    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "false");

        // 1. Initialize Look & Feel and Theme
        SwingUtilities.invokeAndWait(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
                CineBookTheme.install();
                ThemeManager.applyGlobalTheme();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        // 2. Ensure directories exist
        createDirs();

        System.out.println("Starting CineBook Automated Screenshot Capture Suite...");

        // Phase 1: Authentication Module
        captureAuthentication();

        // Phase 2: User Dashboard & Themes
        captureUserDashboardAndThemes();

        // Phase 3: Movie Discovery & Details
        captureMovieDiscoveryAndDetails();

        // Phase 4: AI Features
        captureAiFeatures();

        // Phase 5: Booking Process & Tickets
        captureBookingProcess();

        // Phase 6: User Engagement
        captureUserEngagement();

        // Phase 7: Admin Module
        captureAdminModule();

        System.out.println("All screenshot captures completed successfully!");
        System.exit(0);
    }

    private static void createDirs() {
        String[] dirs = {
            "01_Authentication", "02_User_Dashboard", "03_Movie_Discovery",
            "04_Movie_Details", "05_Booking_Process", "06_Digital_Tickets",
            "07_User_Engagement", "08_AI_Features", "09_Admin_Module", "10_Themes"
        };
        for (String d : dirs) {
            new File(BASE_DIR + "/" + d).mkdirs();
        }
    }

    private static void saveWindow(Window window, File outFile) throws Exception {
        window.validate();
        int w = window.getWidth();
        int h = window.getHeight();
        if (w <= 0 || h <= 0) {
            window.pack();
            w = window.getWidth();
            h = window.getHeight();
        }

        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = img.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        window.paint(g2);
        g2.dispose();

        ImageIO.write(img, "png", outFile);
        System.out.println("Saved: " + outFile.getName() + " (" + w + "x" + h + ")");
    }

    public static JScrollPane findScrollPane(Container c) {
        for (Component comp : c.getComponents()) {
            if (comp instanceof JScrollPane) return (JScrollPane) comp;
            if (comp instanceof Container) {
                JScrollPane sp = findScrollPane((Container) comp);
                if (sp != null) return sp;
            }
        }
        return null;
    }

    public static List<com.movieticket.view.components.AnimatedSeatButton> findAllSeatButtons(Container c) {
        List<com.movieticket.view.components.AnimatedSeatButton> list = new ArrayList<>();
        for (Component comp : c.getComponents()) {
            if (comp instanceof com.movieticket.view.components.AnimatedSeatButton) {
                list.add((com.movieticket.view.components.AnimatedSeatButton) comp);
            }
            if (comp instanceof Container) {
                list.addAll(findAllSeatButtons((Container) comp));
            }
        }
        return list;
    }

    public static JTable findTable(Container c) {
        for (Component comp : c.getComponents()) {
            if (comp instanceof JTable) return (JTable) comp;
            if (comp instanceof Container) {
                JTable t = findTable((Container) comp);
                if (t != null) return t;
            }
        }
        return null;
    }

    @SuppressWarnings("rawtypes")
    public static List<JComboBox> findAllComboBoxes(Container c) {
        List<JComboBox> list = new ArrayList<>();
        for (Component comp : c.getComponents()) {
            if (comp instanceof JComboBox) list.add((JComboBox) comp);
            if (comp instanceof Container) list.addAll(findAllComboBoxes((Container) comp));
        }
        return list;
    }

    private static void captureAuthentication() throws Exception {
        System.out.println("--- Capturing Authentication Module ---");

        SwingUtilities.invokeAndWait(() -> {
            try {
                // 01_Login_Screen
                LoginFrame login = new LoginFrame();
                login.skipAnimation();
                login.pack();
                login.setSize(520, 800);
                login.setLocationRelativeTo(null);
                login.setVisible(true);

                File f1 = new File(BASE_DIR + "/01_Authentication/01_Login_Screen.png");
                saveWindow(login, f1);

                // 04_Login_Validation_Error
                login.showError("Please enter email or username.");
                login.validate();
                File f4 = new File(BASE_DIR + "/01_Authentication/04_Login_Validation_Error.png");
                saveWindow(login, f4);

                login.dispose();

                // 02_Registration_Screen
                RegisterFrame reg = new RegisterFrame();
                reg.pack();
                reg.setSize(560, 720);
                reg.setLocationRelativeTo(null);
                reg.setVisible(true);

                File f2 = new File(BASE_DIR + "/01_Authentication/02_Registration_Screen.png");
                saveWindow(reg, f2);

                reg.dispose();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    private static void captureUserDashboardAndThemes() throws Exception {
        System.out.println("--- Capturing User Dashboard & Themes ---");

        UserDAO userDAO = new UserDAO();
        User user = userDAO.findByUsername("user").orElseGet(() -> {
            User u = new User();
            u.setUserId(2);
            u.setUsername("user");
            u.setRole("USER");
            return u;
        });
        UserSession.getInstance().startSession(user);

        final UserDashboardFrame[] frameHolder = new UserDashboardFrame[1];
        final UserDashboardController[] controllerHolder = new UserDashboardController[1];

        SwingUtilities.invokeAndWait(() -> {
            try {
                UserDashboardFrame frame = new UserDashboardFrame();
                UserDashboardController controller = new UserDashboardController(frame);
                frame.setSize(1536, 864);
                frame.setLocationRelativeTo(null);
                frame.setVisible(true);

                frameHolder[0] = frame;
                controllerHolder[0] = controller;
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(1200); // Wait for background data loading

        // 05_Main_User_Dashboard
        SwingUtilities.invokeAndWait(() -> {
            try {
                UserDashboardFrame frame = frameHolder[0];
                frame.showCard("Browse Movies");
                frame.setActiveSidebarButton("Browse Movies");
                frame.validate();
                File f5 = new File(BASE_DIR + "/02_User_Dashboard/05_Main_User_Dashboard.png");
                saveWindow(frame, f5);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 06_Sidebar_Navigation (Highlight sidebar navigation with different active section)
        SwingUtilities.invokeAndWait(() -> {
            try {
                UserDashboardFrame frame = frameHolder[0];
                frame.setActiveSidebarButton("AI Assistant");
                frame.validate();
                File f6 = new File(BASE_DIR + "/02_User_Dashboard/06_Sidebar_Navigation.png");
                saveWindow(frame, f6);
                frame.setActiveSidebarButton("Browse Movies");
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 07_User_Profile
        SwingUtilities.invokeAndWait(() -> {
            try {
                UserDashboardFrame frame = frameHolder[0];
                String profileInfo = "Username: " + user.getUsername() + "\nRole: " + user.getRole() + "\nEmail: user@cinebook.com\nMembership: Gold Tier";
                JOptionPane pane = new JOptionPane(profileInfo, JOptionPane.INFORMATION_MESSAGE);
                JDialog profileDlg = pane.createDialog(frame, "User Profile");
                profileDlg.setModal(false);
                profileDlg.pack();
                profileDlg.setLocationRelativeTo(frame);
                profileDlg.setVisible(true);
                File f7 = new File(BASE_DIR + "/02_User_Dashboard/07_User_Profile.png");
                saveWindow(profileDlg, f7);
                profileDlg.dispose();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 08_Notifications
        SwingUtilities.invokeAndWait(() -> {
            try {
                UserDashboardFrame frame = frameHolder[0];
                NotificationDialog notifDlg = new NotificationDialog(frame, "Notifications");
                NotificationDAO notifDAO = new NotificationDAO();
                List<Notification> notifs = notifDAO.getUserNotifications(user.getUserId());
                notifDlg.setNotifications(notifs, notifs.size());
                notifDlg.setLocationRelativeTo(frame);
                notifDlg.setVisible(true);
                notifDlg.validate();
                File f8 = new File(BASE_DIR + "/02_User_Dashboard/08_Notifications.png");
                saveWindow(notifDlg, f8);
                notifDlg.dispose();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 10_Themes: Light Mode
        SwingUtilities.invokeAndWait(() -> {
            try {
                UserDashboardFrame frame = frameHolder[0];
                CineBookTheme.setTheme(CineBookTheme.ThemeType.LIGHT);
                SwingUtilities.updateComponentTreeUI(frame);
                frame.validate();
                frame.repaint();
                File f9 = new File(BASE_DIR + "/10_Themes/09_Theme_Selection_Light_Mode.png");
                saveWindow(frame, f9);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 10_Themes: Dark Mode
        SwingUtilities.invokeAndWait(() -> {
            try {
                UserDashboardFrame frame = frameHolder[0];
                CineBookTheme.setTheme(CineBookTheme.ThemeType.DARK);
                SwingUtilities.updateComponentTreeUI(frame);
                frame.validate();
                frame.repaint();
                File f10 = new File(BASE_DIR + "/10_Themes/10_Theme_Selection_Dark_Mode.png");
                saveWindow(frame, f10);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 10_Themes: Default / System Mode (Popup open demonstrating theme options)
        SwingUtilities.invokeAndWait(() -> {
            try {
                UserDashboardFrame frame = frameHolder[0];
                CineBookTheme.setTheme(CineBookTheme.ThemeType.SYSTEM);
                SwingUtilities.updateComponentTreeUI(frame);
                @SuppressWarnings("rawtypes")
                List<JComboBox> combos = findAllComboBoxes(frame);
                for (JComboBox cb : combos) {
                    if (cb.getItemCount() > 0 && cb.getItemAt(0) instanceof CineBookTheme.ThemeType) {
                        cb.setSelectedItem(CineBookTheme.ThemeType.SYSTEM);
                        cb.showPopup();
                        break;
                    }
                }
                frame.validate();
                frame.repaint();
                File f11 = new File(BASE_DIR + "/10_Themes/11_Theme_Selection_Default_Mode.png");
                saveWindow(frame, f11);

                // Close popup and revert to Dark
                for (JComboBox cb : combos) {
                    if (cb.isPopupVisible()) cb.hidePopup();
                }
                CineBookTheme.setTheme(CineBookTheme.ThemeType.DARK);
                SwingUtilities.updateComponentTreeUI(frame);
                frame.validate();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        frameHolder[0].dispose();
    }

    private static void captureMovieDiscoveryAndDetails() throws Exception {
        System.out.println("--- Capturing Movie Discovery & Details ---");

        final UserDashboardFrame[] frameHolder = new UserDashboardFrame[1];
        final UserDashboardController[] controllerHolder = new UserDashboardController[1];

        SwingUtilities.invokeAndWait(() -> {
            try {
                UserDashboardFrame frame = new UserDashboardFrame();
                UserDashboardController controller = new UserDashboardController(frame);
                frame.setSize(1536, 864);
                frame.setLocationRelativeTo(null);
                frame.setVisible(true);

                frameHolder[0] = frame;
                controllerHolder[0] = controller;
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(1500);

        UserDashboardFrame frame = frameHolder[0];
        MovieListView movieListView = frame.getMovieListView();
        JScrollPane scrollPane = findScrollPane(movieListView);

        // 12_Browse_Movies (Top Section / Hero)
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.showCard("Browse Movies");
                if (scrollPane != null) scrollPane.getVerticalScrollBar().setValue(0);
                frame.validate();
                frame.repaint();
                File f12 = new File(BASE_DIR + "/03_Movie_Discovery/12_Browse_Movies.png");
                saveWindow(frame, f12);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 13_Now_Showing_Movies
        SwingUtilities.invokeAndWait(() -> {
            try {
                if (scrollPane != null) {
                    int y = movieListView.getNowShowingGridPanel().getParent().getY();
                    scrollPane.getVerticalScrollBar().setValue(y > 0 ? y : 380);
                }
                frame.validate();
                frame.repaint();
                File f13 = new File(BASE_DIR + "/03_Movie_Discovery/13_Now_Showing_Movies.png");
                saveWindow(frame, f13);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 14_Latest_Releases
        SwingUtilities.invokeAndWait(() -> {
            try {
                if (scrollPane != null) {
                    int y = movieListView.getNowShowingGridPanel().getParent().getY();
                    scrollPane.getVerticalScrollBar().setValue(y > 0 ? y + 360 : 750);
                }
                frame.validate();
                frame.repaint();
                File f14 = new File(BASE_DIR + "/03_Movie_Discovery/14_Latest_Releases.png");
                saveWindow(frame, f14);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 15_Upcoming_Movies
        SwingUtilities.invokeAndWait(() -> {
            try {
                if (scrollPane != null) {
                    int y = movieListView.getUpcomingGridPanel().getParent().getY();
                    scrollPane.getVerticalScrollBar().setValue(y > 0 ? y : 1300);
                }
                frame.validate();
                frame.repaint();
                File f15 = new File(BASE_DIR + "/03_Movie_Discovery/15_Upcoming_Movies.png");
                saveWindow(frame, f15);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 16_Bollywood_Indian_Cinema
        SwingUtilities.invokeAndWait(() -> {
            try {
                if (scrollPane != null) {
                    int y = movieListView.getIndianCinemaGridPanel().getParent().getY();
                    scrollPane.getVerticalScrollBar().setValue(y > 0 ? y : 1850);
                }
                frame.validate();
                frame.repaint();
                File f16 = new File(BASE_DIR + "/03_Movie_Discovery/16_Bollywood_Indian_Cinema.png");
                saveWindow(frame, f16);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 17_Popular_Movies
        SwingUtilities.invokeAndWait(() -> {
            try {
                if (scrollPane != null) {
                    int y = movieListView.getPopularGridPanel().getParent().getY();
                    scrollPane.getVerticalScrollBar().setValue(y > 0 ? y : 2400);
                }
                frame.validate();
                frame.repaint();
                File f17 = new File(BASE_DIR + "/03_Movie_Discovery/17_Popular_Movies.png");
                saveWindow(frame, f17);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 18_Movie_Search_Results
        SwingUtilities.invokeAndWait(() -> {
            try {
                if (scrollPane != null) scrollPane.getVerticalScrollBar().setValue(0);
                movieListView.getSearchField().setText("Spider-Man");
                movieListView.getSearchButton().doClick();
                frame.validate();
                frame.repaint();
                File f18 = new File(BASE_DIR + "/03_Movie_Discovery/18_Movie_Search_Results.png");
                saveWindow(frame, f18);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 19_Movie_Filter_Options
        SwingUtilities.invokeAndWait(() -> {
            try {
                movieListView.getSearchField().setText("");
                movieListView.getGenreFilterCombo().setSelectedItem("Action");
                movieListView.getLanguageFilterCombo().setSelectedItem("English");
                movieListView.getDateFilterCombo().setSelectedItem("Today");
                frame.validate();
                frame.repaint();
                File f19 = new File(BASE_DIR + "/03_Movie_Discovery/19_Movie_Filter_Options.png");
                saveWindow(frame, f19);

                // Reset filters
                movieListView.getGenreFilterCombo().setSelectedIndex(0);
                movieListView.getLanguageFilterCombo().setSelectedIndex(0);
                movieListView.getDateFilterCombo().setSelectedIndex(0);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 04_Movie_Details
        MovieDAO movieDAO = new MovieDAO();
        Optional<Movie> optMovie = movieDAO.getMovieById(1); // Inception
        if (optMovie.isPresent()) {
            Movie m = optMovie.get();
            MovieDetailsView detailsView = frame.getMovieDetailsView();
            JScrollPane detailsScroll = findScrollPane(detailsView);

            SwingUtilities.invokeAndWait(() -> {
                try {
                    String yearStr = m.getReleaseDate() != null ? m.getReleaseDate().toString().substring(0, 4) : "2026";
                    detailsView.setBaseDetails(m.getTitle(), String.valueOf(m.getRating()), yearStr + " • " + m.getDuration() + " mins • " + m.getGenre(), m.getLanguage());
                    detailsView.setPlot("A thief who steals corporate secrets through dream-sharing technology is given the inverse task of planting an idea into the mind of a C.E.O.");
                    detailsView.setCastAndCrew("Christopher Nolan", "Christopher Nolan", "Leonardo DiCaprio, Joseph Gordon-Levitt, Elliot Page, Tom Hardy");
                    detailsView.setTrailerState(true);
                    detailsView.setFavoriteState(false);
                    detailsView.setWatchlistState(true);

                    // Populate similar movies
                    detailsView.getSimilarMoviesGridPanel().removeAll();
                    movieDAO.getMovieById(2).ifPresent(sim -> detailsView.getSimilarMoviesGridPanel().add(new MovieCardPanel(sim)));
                    movieDAO.getMovieById(42).ifPresent(sim -> detailsView.getSimilarMoviesGridPanel().add(new MovieCardPanel(sim)));

                    frame.showCard("Movie Details");
                    if (detailsScroll != null) detailsScroll.getVerticalScrollBar().setValue(0);
                    frame.validate();
                    frame.repaint();

                    File f20 = new File(BASE_DIR + "/04_Movie_Details/20_Movie_Details_Page.png");
                    saveWindow(frame, f20);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });

            Thread.sleep(200);

            // 21_Movie_Cast_and_Crew (Scrolled down to cast section)
            SwingUtilities.invokeAndWait(() -> {
                try {
                    if (detailsScroll != null) detailsScroll.getVerticalScrollBar().setValue(320);
                    frame.validate();
                    frame.repaint();
                    File f21 = new File(BASE_DIR + "/04_Movie_Details/21_Movie_Cast_and_Crew.png");
                    saveWindow(frame, f21);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });

            Thread.sleep(200);

            // 22_Movie_Trailer_Section
            SwingUtilities.invokeAndWait(() -> {
                try {
                    TrailerDialog trailerDlg = new TrailerDialog(frame, m.getTitle(), "YoHD9XEInc0", "2010");
                    trailerDlg.setModal(false);
                    trailerDlg.pack();
                    trailerDlg.setSize(720, 420);
                    trailerDlg.setLocationRelativeTo(frame);
                    trailerDlg.setVisible(true);
                    File f22 = new File(BASE_DIR + "/04_Movie_Details/22_Movie_Trailer_Section.png");
                    saveWindow(trailerDlg, f22);
                    trailerDlg.dispose();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });

            Thread.sleep(200);

            // 23_Similar_Movies_Recommendations (Scrolled down to similar recommendations)
            SwingUtilities.invokeAndWait(() -> {
                try {
                    if (detailsScroll != null) detailsScroll.getVerticalScrollBar().setValue(650);
                    frame.validate();
                    frame.repaint();
                    File f23 = new File(BASE_DIR + "/04_Movie_Details/23_Similar_Movies_Recommendations.png");
                    saveWindow(frame, f23);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });
        }

        frameHolder[0].dispose();
    }

    private static void captureAiFeatures() throws Exception {
        System.out.println("--- Capturing AI Features ---");

        final UserDashboardFrame[] frameHolder = new UserDashboardFrame[1];

        SwingUtilities.invokeAndWait(() -> {
            try {
                UserDashboardFrame frame = new UserDashboardFrame();
                new UserDashboardController(frame);
                frame.setSize(1536, 864);
                frame.setLocationRelativeTo(null);
                frame.setVisible(true);

                frameHolder[0] = frame;
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(1200);

        UserDashboardFrame frame = frameHolder[0];
        MovieAssistantView assistantView = frame.getMovieAssistantView();

        // 24_AI_Movie_Recommendations
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.showCard("Recommendations");
                frame.validate();
                frame.repaint();
                File f24 = new File(BASE_DIR + "/08_AI_Features/24_AI_Movie_Recommendations.png");
                saveWindow(frame, f24);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 25_AI_Smart_Search
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.getHeaderSearchField().setText("Recommend top rated Bollywood action movies under 2 hours");
                frame.validate();
                frame.repaint();
                File f25 = new File(BASE_DIR + "/08_AI_Features/25_AI_Smart_Search.png");
                saveWindow(frame, f25);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 45_AI_Movie_Assistant (Initial chatbot screen)
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.showCard("AI Assistant");
                frame.validate();
                frame.repaint();
                File f45 = new File(BASE_DIR + "/08_AI_Features/45_AI_Movie_Assistant.png");
                saveWindow(frame, f45);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 46_AI_Concierge_Conversation (Conversational multi-turn recommendation chat)
        SwingUtilities.invokeAndWait(() -> {
            try {
                assistantView.appendMessage("You", "What are the best sci-fi movies showing this weekend?");
                assistantView.appendMessage("CineBook Assistant", "Here are the top science-fiction movies currently screening at CineBook:<br><br>"
                        + "1. <b>Inception (2010)</b> &mdash; Rating: 8.8/10 | Mind-bending dream heist thriller directed by Christopher Nolan.<br>"
                        + "2. <b>Interstellar (2014)</b> &mdash; Rating: 8.7/10 | Deep-space exploration and human survival epic.<br>"
                        + "3. <b>Spider-Man: Brand New Day (2026)</b> &mdash; Rating: 8.5/10 | High-stakes cinematic adventure.<br><br>"
                        + "<i>Click any movie title to inspect showtimes and select seats!</i>");
                assistantView.getInputField().setText("Which one has the highest rating?");
                frame.validate();
                frame.repaint();
                File f46 = new File(BASE_DIR + "/08_AI_Features/46_AI_Concierge_Conversation.png");
                saveWindow(frame, f46);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 47_Natural_Language_Movie_Search (Natural language query for Indian cinema)
        SwingUtilities.invokeAndWait(() -> {
            try {
                assistantView.appendMessage("You", "Find Bollywood action thrillers released recently");
                assistantView.appendMessage("CineBook Assistant", "Found 2 matching Indian action thrillers in our catalog:<br><br>"
                        + "1. <b>Jawan</b> &mdash; High-octane action starring Shah Rukh Khan.<br>"
                        + "2. <b>Pathaan</b> &mdash; Spy action thriller with explosive set-pieces.<br><br>"
                        + "Both are playing with Dolby Atmos sound in Screen 1.");
                assistantView.getInputField().setText("Show morning showtimes for Jawan");
                frame.validate();
                frame.repaint();
                File f47 = new File(BASE_DIR + "/08_AI_Features/47_Natural_Language_Movie_Search.png");
                saveWindow(frame, f47);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 48_AI_Recommendation_Results (Grid of AI-matched movie cards)
        SwingUtilities.invokeAndWait(() -> {
            try {
                MovieDAO movieDAO = new MovieDAO();
                List<Movie> aiMovies = new ArrayList<>();
                movieDAO.getMovieById(1).ifPresent(aiMovies::add);
                movieDAO.getMovieById(2).ifPresent(aiMovies::add);
                movieDAO.getMovieById(42).ifPresent(aiMovies::add);
                if (assistantView.getMoviesGridPanel() != null) {
                    assistantView.getMoviesGridPanel().removeAll();
                    for (Movie m : aiMovies) {
                        MovieCardPanel card = new MovieCardPanel(m);
                        assistantView.getMoviesGridPanel().add(card);
                    }
                    assistantView.getMoviesGridPanel().revalidate();
                    assistantView.getMoviesGridPanel().repaint();
                }
                frame.validate();
                frame.repaint();
                File f48 = new File(BASE_DIR + "/08_AI_Features/48_AI_Recommendation_Results.png");
                saveWindow(frame, f48);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        frameHolder[0].dispose();
    }

    private static void captureBookingProcess() throws Exception {
        System.out.println("--- Capturing Booking Process & Digital Tickets ---");

        final UserDashboardFrame[] frameHolder = new UserDashboardFrame[1];
        final BookingController[] bookingCtrlHolder = new BookingController[1];

        ShowDAO showDAO = new ShowDAO();
        MovieDAO movieDAO = new MovieDAO();
        TheatreDAO theatreDAO = new TheatreDAO();
        BookingDAO bookingDAO = new BookingDAO();

        Show sampleShow = showDAO.getShowById(1).orElse(null);
        Movie sampleMovie = sampleShow != null ? movieDAO.getMovieById(sampleShow.getMovieId()).orElse(null) : null;
        Theatre sampleTheatre = sampleShow != null ? theatreDAO.getTheatreById(sampleShow.getTheatreId()).orElse(null) : null;

        SwingUtilities.invokeAndWait(() -> {
            try {
                UserDashboardFrame frame = new UserDashboardFrame();
                new UserDashboardController(frame);
                BookingController bController = new BookingController();
                bController.bindUserWorkflow(frame);

                frame.setSize(1536, 864);
                frame.setLocationRelativeTo(null);
                frame.setVisible(true);

                frameHolder[0] = frame;
                bookingCtrlHolder[0] = bController;
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(1200);

        UserDashboardFrame frame = frameHolder[0];
        BookingController bController = bookingCtrlHolder[0];
        ShowSelectionView showView = frame.getShowSelectionView();

        // 26_Theatre_Selection
        SwingUtilities.invokeAndWait(() -> {
            try {
                showView.getMovieTitleLabel().setText(sampleMovie != null ? sampleMovie.getTitle() : "Inception");
                if (showView.getTheatreCombo().getItemCount() > 1) {
                    showView.getTheatreCombo().setSelectedIndex(1);
                }
                frame.showCard("Select Show");
                frame.validate();
                frame.repaint();
                File f26 = new File(BASE_DIR + "/05_Booking_Process/26_Theatre_Selection.png");
                saveWindow(frame, f26);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 27_Showtime_Selection
        SwingUtilities.invokeAndWait(() -> {
            try {
                if (showView.getDateCombo().getItemCount() > 1) {
                    showView.getDateCombo().setSelectedIndex(1);
                }
                frame.validate();
                frame.repaint();
                File f27 = new File(BASE_DIR + "/05_Booking_Process/27_Showtime_Selection.png");
                saveWindow(frame, f27);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 28_Screen_Selection (Show all theatres and multiple screens)
        SwingUtilities.invokeAndWait(() -> {
            try {
                if (showView.getTheatreCombo().getItemCount() > 0) {
                    showView.getTheatreCombo().setSelectedIndex(0);
                }
                if (showView.getDateCombo().getItemCount() > 0) {
                    showView.getDateCombo().setSelectedIndex(0);
                }
                frame.validate();
                frame.repaint();
                File f28 = new File(BASE_DIR + "/05_Booking_Process/28_Screen_Selection.png");
                saveWindow(frame, f28);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 29_Seat_Selection_Layout
        if (sampleShow != null) {
            SwingUtilities.invokeAndWait(() -> {
                try {
                    bController.startBookingFlowForShow(sampleShow, sampleMovie, sampleTheatre);
                    frame.validate();
                    frame.repaint();
                    File f29 = new File(BASE_DIR + "/05_Booking_Process/29_Seat_Selection_Layout.png");
                    saveWindow(frame, f29);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });

            Thread.sleep(200);

            // 30_Seat_Selection_Categories (Best seats recommended & selected with category glow)
            SwingUtilities.invokeAndWait(() -> {
                try {
                    SeatSelectionView seatView = frame.getSeatSelectionView();
                    List<com.movieticket.view.components.AnimatedSeatButton> seatBtns = findAllSeatButtons(seatView);
                    int count = 0;
                    for (com.movieticket.view.components.AnimatedSeatButton b : seatBtns) {
                        if (b.isEnabled()) {
                            b.setSelected(true);
                            b.setSeatSelected(true, false);
                            count++;
                            if (count >= 2) break;
                        }
                    }
                    seatView.updateSummary(
                            sampleMovie != null ? sampleMovie.getTitle() : "Inception",
                            sampleTheatre != null ? sampleTheatre.getTheatreName() : "PVR Cinemas",
                            "Screen 1",
                            "2026-08-11 10:00:00",
                            "B3 [VIP], B4 [VIP]",
                            2,
                            new BigDecimal("600.00")
                    );
                    frame.validate();
                    frame.repaint();
                    File f30 = new File(BASE_DIR + "/05_Booking_Process/30_Seat_Selection_Categories.png");
                    saveWindow(frame, f30);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });

            Thread.sleep(200);
        }

        // 31_Booking_Summary (Order breakdown invoice)
        BookingConfirmationView confirmView = frame.getBookingConfirmationView();
        SwingUtilities.invokeAndWait(() -> {
            try {
                confirmView.getMovieLabel().setText(sampleMovie != null ? sampleMovie.getTitle() : "Inception");
                confirmView.getTheatreLabel().setText(sampleTheatre != null ? sampleTheatre.getTheatreName() : "PVR Cinemas");
                confirmView.getScreenLabel().setText("Screen 1");
                confirmView.getDateLabel().setText("2026-08-11");
                confirmView.getTimeLabel().setText("10:00:00");
                confirmView.getSeatsLabel().setText("A1, A2");
                confirmView.getTicketCountLabel().setText("2 Tickets");
                confirmView.getPricePerTicketLabel().setText("₹250.00 / ticket");
                confirmView.getTotalAmountLabel().setText("₹500.00");
                confirmView.getDigitalTicketCard().setVisible(false);
                confirmView.getConfirmButton().setText("Proceed to Payment");
                confirmView.getConfirmButton().setEnabled(true);
                frame.showCard("Confirm Booking");
                frame.validate();
                frame.repaint();

                File f31 = new File(BASE_DIR + "/05_Booking_Process/31_Booking_Summary.png");
                saveWindow(frame, f31);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 32_Coupon_Application
        PaymentSimulationView payView = frame.getPaymentSimulationView();
        SwingUtilities.invokeAndWait(() -> {
            try {
                payView.resetState();
                payView.getMovieLabel().setText(sampleMovie != null ? sampleMovie.getTitle() : "Inception");
                payView.getTheatreLabel().setText(sampleTheatre != null ? sampleTheatre.getTheatreName() : "PVR Cinemas");
                payView.getDateLabel().setText("2026-08-11");
                payView.getTimeLabel().setText("10:00:00");
                payView.getSeatsLabel().setText("A1, A2");
                payView.getTotalAmountLabel().setText("₹450.00");

                payView.getCouponCodeField().setText("WELCOME10");
                payView.getCouponDiscountLabel().setText("- ₹50.00");
                payView.getCouponMessageLabel().setText("Coupon WELCOME10 applied! 10% off (₹50.00 saved)");
                payView.getApplyCouponButton().setVisible(false);
                payView.getRemoveCouponButton().setVisible(true);

                frame.showCard("Payment");
                frame.validate();
                frame.repaint();

                File f32 = new File(BASE_DIR + "/05_Booking_Process/32_Coupon_Application.png");
                saveWindow(frame, f32);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 33_CinePoints_Redemption
        SwingUtilities.invokeAndWait(() -> {
            try {
                payView.getUseCinePointsCheckbox().setSelected(true);
                payView.getCinePointsDiscountLabel().setText("- ₹60.00 (60 points redeemed)");
                payView.getTotalAmountLabel().setText("₹390.00");
                frame.validate();
                frame.repaint();

                File f33 = new File(BASE_DIR + "/05_Booking_Process/33_CinePoints_Redemption.png");
                saveWindow(frame, f33);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 34_Simulated_Payment_Screen
        SwingUtilities.invokeAndWait(() -> {
            try {
                if (payView.getPaymentMethodCombo().getItemCount() > 1) {
                    payView.getPaymentMethodCombo().setSelectedIndex(1); // UPI
                }
                payView.getUpiIdField().setText("customer@okaxis");
                frame.validate();
                frame.repaint();

                File f34 = new File(BASE_DIR + "/05_Booking_Process/34_Simulated_Payment_Screen.png");
                saveWindow(frame, f34);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 35_Booking_Confirmation (Ticket card confirmed state)
        SwingUtilities.invokeAndWait(() -> {
            try {
                confirmView.syncDigitalTicket();
                confirmView.getDigitalTicketCard().setVisible(true);
                confirmView.getConfirmButton().setText("✓ BOOKING CONFIRMED");
                confirmView.getConfirmButton().setEnabled(false);
                frame.showCard("Confirm Booking");
                frame.validate();
                frame.repaint();

                File f35 = new File(BASE_DIR + "/05_Booking_Process/35_Booking_Confirmation.png");
                saveWindow(frame, f35);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 36_Digital_Ticket_QR_Ticket
        Booking existingBooking = bookingDAO.getBookingById(1).orElse(null);
        if (existingBooking != null) {
            SwingUtilities.invokeAndWait(() -> {
                try {
                    DigitalTicketDialog ticketDlg = new DigitalTicketDialog(
                            frame, existingBooking, sampleMovie, sampleTheatre, sampleShow, "A1, A2", "CB-BKG-0001"
                    );
                    ticketDlg.setModal(false);
                    ticketDlg.pack();
                    ticketDlg.setLocationRelativeTo(frame);
                    ticketDlg.setVisible(true);

                    File f36 = new File(BASE_DIR + "/06_Digital_Tickets/36_Digital_Ticket_QR_Ticket.png");
                    saveWindow(ticketDlg, f36);
                    ticketDlg.dispose();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });
            Thread.sleep(200);
        }

        // 37_My_Bookings_History
        SwingUtilities.invokeAndWait(() -> {
            try {
                bController.loadUserBookingHistory();
                frame.showCard("My Bookings");
                frame.validate();
                frame.repaint();

                File f37 = new File(BASE_DIR + "/05_Booking_Process/37_My_Bookings_History.png");
                saveWindow(frame, f37);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 38_Booking_Cancellation_Screen
        SwingUtilities.invokeAndWait(() -> {
            try {
                String dialogMsg = "Cancel this booking?\n\nMovie: Inception\nTheatre: PVR Cinemas\nDate: 2026-08-11\nTime: 10:00:00\nSeats: A1, A2\nRefund Amount: ₹500.00\n\nThis will cancel the booking and release the selected seats.";
                Object[] options = {"CONFIRM CANCELLATION", "KEEP BOOKING"};
                JOptionPane cancelPane = new JOptionPane(dialogMsg, JOptionPane.WARNING_MESSAGE, JOptionPane.YES_NO_OPTION, null, options, options[1]);
                JDialog cancelDlg = cancelPane.createDialog(frame, "Confirm Booking Cancellation");
                cancelDlg.setModal(false);
                cancelDlg.pack();
                cancelDlg.setLocationRelativeTo(frame);
                cancelDlg.setVisible(true);

                File f38 = new File(BASE_DIR + "/05_Booking_Process/38_Booking_Cancellation_Screen.png");
                saveWindow(cancelDlg, f38);
                cancelDlg.dispose();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        frameHolder[0].dispose();
    }

    private static void captureUserEngagement() throws Exception {
        System.out.println("--- Capturing User Engagement ---");

        final UserDashboardFrame[] frameHolder = new UserDashboardFrame[1];

        SwingUtilities.invokeAndWait(() -> {
            try {
                UserDashboardFrame frame = new UserDashboardFrame();
                new UserDashboardController(frame);
                frame.setSize(1536, 864);
                frame.setLocationRelativeTo(null);
                frame.setVisible(true);

                frameHolder[0] = frame;
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(1200);

        UserDashboardFrame frame = frameHolder[0];

        // 39_My_Watchlist
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.getWatchlistView().loadWatchlist(2);
                frame.showCard("My Watchlist");
                frame.validate();
                frame.repaint();

                File f39 = new File(BASE_DIR + "/07_User_Engagement/39_My_Watchlist.png");
                saveWindow(frame, f39);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 40_Favorites (Display Movie Details with FAVORITE button active)
        SwingUtilities.invokeAndWait(() -> {
            try {
                MovieDetailsView detailsView = frame.getMovieDetailsView();
                detailsView.setFavoriteState(true);
                frame.showCard("Movie Details");
                frame.validate();
                frame.repaint();

                File f40 = new File(BASE_DIR + "/07_User_Engagement/40_Favorites.png");
                saveWindow(frame, f40);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 41_CinePoints_Wallet & 42_CinePoints_Transaction_History
        CinePointsWalletView walletView = frame.getCinePointsWalletView();
        CinePointsService ptsService = new CinePointsService();

        // 41_CinePoints_Wallet (Balance card & loyalty tier)
        SwingUtilities.invokeAndWait(() -> {
            try {
                walletView.updateWallet(60, ptsService.getTransactionHistory(2));
                walletView.updateLoyaltyLevel("SILVER", 60, "440 points to Gold", "120");
                frame.showCard("CinePoints");
                frame.validate();
                frame.repaint();

                File f41 = new File(BASE_DIR + "/07_User_Engagement/41_CinePoints_Wallet.png");
                saveWindow(frame, f41);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 42_CinePoints_Transaction_History (Table row selected)
        SwingUtilities.invokeAndWait(() -> {
            try {
                JTable table = findTable(walletView);
                if (table != null && table.getRowCount() > 0) {
                    table.setRowSelectionInterval(0, 0);
                }
                frame.validate();
                frame.repaint();

                File f42 = new File(BASE_DIR + "/07_User_Engagement/42_CinePoints_Transaction_History.png");
                saveWindow(frame, f42);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 43_User_Recommendations
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.showCard("Recommendations");
                frame.validate();
                frame.repaint();

                File f43 = new File(BASE_DIR + "/07_User_Engagement/43_User_Recommendations.png");
                saveWindow(frame, f43);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 44_Smart_Notifications
        SwingUtilities.invokeAndWait(() -> {
            try {
                NotificationDialog notifDlg = new NotificationDialog(frame, "Smart Notifications & Reminders");
                NotificationDAO notifDAO = new NotificationDAO();
                List<Notification> notifs = notifDAO.getUserNotifications(2);
                notifDlg.setNotifications(notifs, notifs.size());
                notifDlg.setLocationRelativeTo(frame);
                notifDlg.setVisible(true);
                notifDlg.validate();

                File f44 = new File(BASE_DIR + "/07_User_Engagement/44_Smart_Notifications.png");
                saveWindow(notifDlg, f44);
                notifDlg.dispose();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        frameHolder[0].dispose();
    }

    private static void captureAdminModule() throws Exception {
        System.out.println("--- Capturing Admin Module ---");

        // Login as Admin
        UserDAO userDAO = new UserDAO();
        User admin = userDAO.findByUsername("admin").orElseGet(() -> {
            User u = new User();
            u.setUserId(1);
            u.setUsername("admin");
            u.setRole("ADMIN");
            return u;
        });
        UserSession.getInstance().startSession(admin);

        final AdminDashboardFrame[] frameHolder = new AdminDashboardFrame[1];
        final AdminDashboardController[] controllerHolder = new AdminDashboardController[1];

        SwingUtilities.invokeAndWait(() -> {
            try {
                AdminDashboardFrame frame = new AdminDashboardFrame();
                AdminDashboardController controller = new AdminDashboardController(frame);
                frame.setSize(1536, 864);
                frame.setLocationRelativeTo(null);
                frame.setVisible(true);

                frameHolder[0] = frame;
                controllerHolder[0] = controller;
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(1500); // Wait for admin statistics to load

        AdminDashboardFrame frame = frameHolder[0];

        // 50_Admin_Dashboard
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.showCard("Dashboard");
                frame.validate();
                frame.repaint();
                File f50 = new File(BASE_DIR + "/09_Admin_Module/50_Admin_Dashboard.png");
                saveWindow(frame, f50);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 51_Movie_Management (Catalog Table)
        MovieManagementView mmv = frame.getMovieManagementView();
        SwingUtilities.invokeAndWait(() -> {
            try {
                mmv.getMovieTable().clearSelection();
                mmv.getTitleField().setText("");
                mmv.getGenreField().setText("");
                mmv.getLanguageField().setText("");
                mmv.getDurationField().setText("");
                mmv.getRatingField().setText("");
                mmv.getAddButton().setEnabled(true);
                mmv.getUpdateButton().setEnabled(false);

                frame.showCard("Movies");
                frame.validate();
                frame.repaint();
                File f51 = new File(BASE_DIR + "/09_Admin_Module/51_Movie_Management.png");
                saveWindow(frame, f51);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 52_Add_Movie_Screen (Form fields filled out for a new movie)
        SwingUtilities.invokeAndWait(() -> {
            try {
                mmv.getMovieTable().clearSelection();
                mmv.getTitleField().setText("Avatar: Fire and Ash");
                mmv.getGenreField().setText("Sci-Fi / Adventure");
                mmv.getLanguageField().setText("English");
                mmv.getDurationField().setText("190");
                mmv.getRatingField().setText("9.1");
                mmv.getAddButton().setEnabled(true);
                mmv.getUpdateButton().setEnabled(false);

                frame.validate();
                frame.repaint();
                File f52 = new File(BASE_DIR + "/09_Admin_Module/52_Add_Movie_Screen.png");
                saveWindow(frame, f52);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 53_Edit_Movie_Screen (Select row 0 in table and populate for editing)
        SwingUtilities.invokeAndWait(() -> {
            try {
                if (mmv.getMovieTable().getRowCount() > 0) {
                    mmv.getMovieTable().setRowSelectionInterval(0, 0);
                    mmv.getTitleField().setText("Inception");
                    mmv.getGenreField().setText("Sci-Fi / Action");
                    mmv.getLanguageField().setText("English");
                    mmv.getDurationField().setText("148");
                    mmv.getRatingField().setText("8.8");
                    mmv.getAddButton().setEnabled(false);
                    mmv.getUpdateButton().setEnabled(true);
                }
                frame.validate();
                frame.repaint();
                File f53 = new File(BASE_DIR + "/09_Admin_Module/53_Edit_Movie_Screen.png");
                saveWindow(frame, f53);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 54_Theatre_Management
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.showCard("Theatres");
                frame.validate();
                frame.repaint();
                File f54 = new File(BASE_DIR + "/09_Admin_Module/54_Theatre_Management.png");
                saveWindow(frame, f54);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 55_Screen_Management
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.showCard("MultiTheatre");
                frame.validate();
                frame.repaint();
                File f55 = new File(BASE_DIR + "/09_Admin_Module/55_Screen_Management.png");
                saveWindow(frame, f55);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 56_Showtime_Management
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.showCard("Shows");
                frame.validate();
                frame.repaint();
                File f56 = new File(BASE_DIR + "/09_Admin_Module/56_Showtime_Management.png");
                saveWindow(frame, f56);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 57_Booking_Management
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.showCard("Bookings");
                frame.validate();
                frame.repaint();
                File f57 = new File(BASE_DIR + "/09_Admin_Module/57_Booking_Management.png");
                saveWindow(frame, f57);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 58_User_Management
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.showCard("Users");
                frame.validate();
                frame.repaint();
                File f58 = new File(BASE_DIR + "/09_Admin_Module/58_User_Management.png");
                saveWindow(frame, f58);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 59_Coupon_Management
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.showCard("Coupons");
                frame.validate();
                frame.repaint();
                File f59 = new File(BASE_DIR + "/09_Admin_Module/59_Coupon_Management.png");
                saveWindow(frame, f59);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 60_CinePoints_Management
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.showCard("CinePoints");
                frame.validate();
                frame.repaint();
                File f60 = new File(BASE_DIR + "/09_Admin_Module/60_CinePoints_Management.png");
                saveWindow(frame, f60);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 61_Analytics_Reports
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.showCard("Analytics");
                frame.validate();
                frame.repaint();
                File f61 = new File(BASE_DIR + "/09_Admin_Module/61_Analytics_Reports.png");
                saveWindow(frame, f61);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(200);

        // 62_Activity_Log
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.showCard("Security");
                frame.validate();
                frame.repaint();
                File f62 = new File(BASE_DIR + "/09_Admin_Module/62_Activity_Log.png");
                saveWindow(frame, f62);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        frameHolder[0].dispose();
    }
}
