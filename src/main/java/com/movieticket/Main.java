package com.movieticket;

import com.movieticket.controller.AuthenticationController;
import com.movieticket.dao.UserDAO;

import javax.swing.*;

/**
 * Main.java — Application entry point.
 *
 * Sets Look & Feel, initializes UserDAO and AuthenticationController, and launches the login screen.
 */
public class Main {

    public static void main(String[] args) {

        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try (java.io.PrintWriter pw = new java.io.PrintWriter(new java.io.FileWriter("C:\\NSP\\MovieTicketManagementSystem\\crash.log", true))) {
                pw.println("Uncaught in thread " + thread.getName() + " at " + java.time.LocalDateTime.now() + ":");
                throwable.printStackTrace(pw);
                pw.flush();
            } catch (Exception ignored) {}
        });

        // Set global Swing dark cinema theme
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            com.movieticket.util.ThemeManager.applyGlobalTheme();
        } catch (Exception e) {
            System.err.println("Could not set Look and Feel: " + e.getMessage());
        }

        // Launch the application on the Event Dispatch Thread
        SwingUtilities.invokeLater(() -> {
            try {
                System.out.println("===========================================");
                System.out.println("  " + com.movieticket.util.ThemeManager.APP_DISPLAY_NAME + " — " + com.movieticket.util.ThemeManager.APP_SUBTITLE);
                System.out.println("  Version: 1.0-SNAPSHOT");
                System.out.println("  Java: " + System.getProperty("java.version"));
                System.out.println("===========================================");

                // Initialize DAO and Controller
                UserDAO userDAO = new UserDAO();
                AuthenticationController authController = new AuthenticationController(userDAO);

                // Start application at LoginFrame
                authController.startApplication();
            } catch (Throwable t) {
                try (java.io.PrintWriter pw = new java.io.PrintWriter(new java.io.FileWriter("C:\\NSP\\MovieTicketManagementSystem\\crash.log", true))) {
                    pw.println("Error in invokeLater at " + java.time.LocalDateTime.now() + ":");
                    t.printStackTrace(pw);
                    pw.flush();
                } catch (Exception ignored) {}
            }
        });

        // Seed 2026 Movies asynchronously to avoid blocking the GUI
        new Thread(() -> {
            try {
                if (!Boolean.parseBoolean(System.getenv("CINEBOOK_SKIP_STARTUP_SYNC"))
                        && new com.movieticket.dao.MovieDAO().countMovies() == 0) {
                    com.movieticket.util.DatabaseSeeder.seed2026Movies();
                }
            } catch (Throwable t) {
                try (java.io.PrintWriter pw = new java.io.PrintWriter(new java.io.FileWriter("C:\\NSP\\MovieTicketManagementSystem\\crash.log", true))) {
                    pw.println("Error in seed thread at " + java.time.LocalDateTime.now() + ":");
                    t.printStackTrace(pw);
                    pw.flush();
                } catch (Exception ignored) {}
            }
        }).start();
    }
}
