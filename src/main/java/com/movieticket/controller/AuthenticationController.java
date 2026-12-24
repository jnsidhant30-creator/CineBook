package com.movieticket.controller;

import com.movieticket.dao.UserDAO;
import com.movieticket.model.User;
import com.movieticket.util.AuditService;
import com.movieticket.util.PasswordUtil;
import com.movieticket.util.UserSession;
import com.movieticket.view.AdminDashboardFrame;
import com.movieticket.view.LoginFrame;
import com.movieticket.view.RegisterFrame;
import com.movieticket.view.UserDashboardFrame;

import javax.swing.*;
import java.util.Map;
import com.movieticket.util.WindowTasks;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class AuthenticationController {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int LOCKOUT_DELAY_MS    = 3000; // 3-second delay after 5 failed attempts

    /** Tracks per-username failed attempt count. Cleared on success. */
    private static final Map<String, AtomicInteger> failedAttempts = new ConcurrentHashMap<>();

    private final UserDAO userDAO;
    private LoginFrame loginFrame;
    private RegisterFrame registerFrame;
    private final WindowTasks tasks = new WindowTasks("cinebook-auth-", 1, 2);
    private Future<?> pending;
    private Timer cooldown;
    private long generation;
    private boolean busy, closed;

    public AuthenticationController(UserDAO userDAO) {
        this.userDAO = userDAO;
    }

    public void startApplication() {
        SwingUtilities.invokeLater(() -> {
            try {
                loginFrame = new LoginFrame();
                initLoginListeners();
                loginFrame.setVisible(true);
                // Prime a single connection while the customer types. Lookup always queries the live account.
                tasks.submit(() -> {
                    try (var c = com.movieticket.util.DatabaseConnection.getConnection()) { return !c.isClosed(); }
                }, valid -> {
                    if (!valid && !busy && loginFrame.isShowing()) loginFrame.showError("Database unavailable. Retry login.");
                }, failure -> {
                    if (!busy && loginFrame.isShowing()) loginFrame.showError("Database unavailable. Retry login.");
                });
            } catch (RuntimeException failure) {
                JOptionPane.showMessageDialog(null, "Could not open sign in.", "CineBook", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private void initLoginListeners() {
        loginFrame.getLoginButton().addActionListener(e -> handleLogin());

        loginFrame.getClearButton().addActionListener(e -> {
            cancel();
            loginFrame.setLoading(false);
            loginFrame.clearFields();
        });
        loginFrame.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) { close(); }
            @Override public void windowClosed(java.awt.event.WindowEvent e) { close(); }
        });

        loginFrame.getRegisterButton().addActionListener(e -> {
            loginFrame.setVisible(false);
            if (registerFrame == null) {
                registerFrame = new RegisterFrame();
                initRegisterListeners();
            }
            registerFrame.clearFields();
            registerFrame.setVisible(true);
        });

        loginFrame.getExitButton().addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(loginFrame,
                    "Are you sure you want to exit the application?",
                    "Exit Confirmation", JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                System.exit(0);
            }
        });
    }

    private void initRegisterListeners() {
        registerFrame.getRegisterButton().addActionListener(e -> handleRegistration());

        registerFrame.getClearButton().addActionListener(e -> registerFrame.clearFields());

        registerFrame.getBackButton().addActionListener(e -> {
            registerFrame.setVisible(false);
            loginFrame.setVisible(true);
        });
    }

    private void handleLogin() {
        if (busy || !loginFrame.isShowing()) return;
        String username = loginFrame.getUsernameField().getText().trim();
        String password = new String(loginFrame.getPasswordField().getPassword()).trim();

        // Validate fields
        if (username.isEmpty()) {
            loginFrame.showError("Please enter email or username.");
            return;
        }
        if (password.isEmpty()) {
            loginFrame.showError("Please enter your password.");
            return;
        }

        loginFrame.setLoading(true);
        authenticate(username, password, result -> {
            if (!loginFrame.isShowing()) return;
            User user = result.user();
            if (user == null) {
                AuditService.logLogin(result.id(), "UNKNOWN", AuditService.LOGIN_FAILED,
                        result.id()==0 ? "Failed login attempt for unknown user" : "Failed login attempt for '" + username + "'");
                loginFrame.showError("Invalid email or password.");
                return;
            }
            UserSession.getInstance().startSession(user);
            AuditService.logLogin(user.getUserId(), user.getRole(), AuditService.LOGIN_SUCCESS,
                    "User '" + username + "' logged in");
            loginFrame.showSuccess(() -> openDashboard(user));
        }, error -> {
            if (loginFrame.isShowing()) loginFrame.showError("Cannot sign in. Check MySQL and retry.");
        });
    }

    record Result(int id, User user) {}

    // Only the EDT owns the attempt generation and is allowed to publish a session.
    void authenticate(String username, String password, Consumer<Result> finish, Consumer<Throwable> fail) {
        if (closed || busy) return;
        busy = true;
        long attempt = ++generation;
        Runnable submit = () -> {
            if (attempt != generation) return;
            pending = tasks.submit(() -> {
                var found = userDAO.authenticateLookup(username);
                if (found.isEmpty()) return new Result(0, null);
                User user = found.get();
                boolean passwordMatches = checkPassword(password, user.getPassword());
                boolean permitted = "USER".equalsIgnoreCase(user.getRole()) || "ADMIN".equalsIgnoreCase(user.getRole());
                return new Result(user.getUserId(), passwordMatches && permitted
                        ? new User(user.getUserId(), user.getUsername(), null, user.getRole()) : null);
            }, result -> {
                if (attempt != generation) return;
                pending = null;
                busy = false;
                if (result.user() == null) failedAttempts.computeIfAbsent(username, k -> new AtomicInteger()).incrementAndGet();
                else failedAttempts.remove(username);
                finish.accept(result);
            }, error -> {
                if (attempt != generation) return;
                pending = null;
                busy = false;
                fail.accept(error);
            });
        };
        AtomicInteger counter = failedAttempts.get(username);
        if (counter != null && counter.get() >= MAX_FAILED_ATTEMPTS) {
            cooldown = new Timer(LOCKOUT_DELAY_MS, e -> { cooldown = null; submit.run(); });
            cooldown.setRepeats(false);
            cooldown.start();
        } else submit.run();
    }

    void cancel() {
        generation++;
        if (cooldown != null) cooldown.stop();
        cooldown = null;
        if (pending != null) pending.cancel(true);
        pending = null;
        busy = false;
    }

    void close() {
        closed = true;
        cancel();
        tasks.close();
    }

    private void openDashboard(User user) {
        JFrame dashboard = null;
        try {
            if ("ADMIN".equalsIgnoreCase(user.getRole())) {
                var admin = new AdminDashboardFrame();
                dashboard = admin;
                new AdminDashboardController(admin);
            } else {
                var customer = new UserDashboardFrame();
                dashboard = customer;
                new UserDashboardController(customer);
            }
            dashboard.setVisible(true);
            loginFrame.clearFields();
            loginFrame.dispose();
            if (registerFrame != null) registerFrame.dispose();
        } catch (RuntimeException failure) {
            if (dashboard != null) dashboard.dispose();
            UserSession.getInstance().clearSession();
            loginFrame.showError("Dashboard unavailable. Please retry.");
        }
    }

    /**
     * Checks a supplied password against a stored value.
     * Supports both BCrypt hashes (new accounts) and plaintext (legacy accounts).
     * Never logs either value.
     */
    private boolean checkPassword(String supplied, String stored) {
        if (stored == null || supplied == null) return false;
        if (PasswordUtil.isBcryptHash(stored)) {
            return PasswordUtil.verifyPassword(supplied, stored);
        }
        // Legacy plaintext comparison for existing accounts
        return stored.equals(supplied);
    }

    private void handleRegistration() {
        String username = registerFrame.getUsernameField().getText().trim();
        String password = new String(registerFrame.getPasswordField().getPassword()).trim();
        String confirmPassword = new String(registerFrame.getConfirmPasswordField().getPassword()).trim();

        // Validation checks
        if (username.isEmpty()) {
            JOptionPane.showMessageDialog(registerFrame, "Please enter username.",
                    "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (password.isEmpty()) {
            JOptionPane.showMessageDialog(registerFrame, "Please enter password.",
                    "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (confirmPassword.isEmpty()) {
            JOptionPane.showMessageDialog(registerFrame, "Please confirm your password.",
                    "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (!password.equals(confirmPassword)) {
            JOptionPane.showMessageDialog(registerFrame, "Passwords do not match.",
                    "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        registerFrame.getRegisterButton().setEnabled(false);
        registerFrame.getBackButton().setEnabled(false);
        tasks.submit(() -> {
            if (userDAO.authenticateLookup(username).isPresent()) return 0;
            int id = userDAO.createUser(new User(0, username, PasswordUtil.hashPassword(password), "USER"));
            if (id > 0) AuditService.logLogin(id, "USER", AuditService.USER_CREATED,
                    "New user registered: '" + username + "'");
            return id;
        }, id -> {
            registrationFinished();
            if (id <= 0) {
                JOptionPane.showMessageDialog(registerFrame, id == 0 ? "Username already exists." : "Registration failed.",
                        "Registration Failed", JOptionPane.ERROR_MESSAGE);
                return;
            }
            JOptionPane.showMessageDialog(registerFrame, "Registration successful. Please login.");
            registerFrame.clearFields();
            registerFrame.setVisible(false);
            loginFrame.setVisible(true);
        }, failure -> {
            registrationFinished();
            JOptionPane.showMessageDialog(registerFrame, "Check the database connection and retry.",
                    "Registration failed", JOptionPane.ERROR_MESSAGE);
        });
    }

    private void registrationFinished() {
        registerFrame.getRegisterButton().setEnabled(true);
        registerFrame.getBackButton().setEnabled(true);
    }
}
