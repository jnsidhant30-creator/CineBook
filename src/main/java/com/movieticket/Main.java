package com.movieticket;

import com.movieticket.controller.AuthenticationController;
import com.movieticket.dao.UserDAO;
import com.movieticket.util.CineBookTheme;
import com.movieticket.util.DatabaseConnection;
import com.movieticket.util.ThemeManager;

import javax.swing.*;

public class Main {
    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler((thread, failure) ->
                System.err.println("CineBook failed on " + thread.getName() + " (" + failure.getClass().getSimpleName() + ")"));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            com.movieticket.util.ImageLoader.shutdown();
            DatabaseConnection.shutdown();
        }, "cinebook-shutdown"));
        CineBookTheme.prepare();
        SwingUtilities.invokeLater(() -> {
            try {
                ThemeManager.applyGlobalTheme();
                new AuthenticationController(new UserDAO()).startApplication();
            } catch (RuntimeException failure) {
                JOptionPane.showMessageDialog(null, "Could not initialize CineBook.", "Startup error", JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}
