package com.movieticket.controller;

import com.movieticket.service.AiConciergeService;
import com.movieticket.view.MovieAssistantView;
import javax.swing.*;
import java.util.List;
import java.util.concurrent.*;

/** All state transitions and publication happen on the EDT. Workers receive immutable snapshots. */
public final class AssistantController implements AutoCloseable {
    private final MovieAssistantView view;
    private final AiConciergeService service;
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(1,2,20,TimeUnit.SECONDS,
            new SynchronousQueue<>(),Thread.ofPlatform().daemon().name("cinebook-chat-",0).factory());
    private final Timer deadline = new Timer(28000, e -> stop("Request timed out. Please retry."));
    private List<Integer> context = List.of();
    private List<Integer> lastContext = List.of();
    private String last;
    private Future<?> pending;
    private long generation;

    public AssistantController(MovieAssistantView view, AiConciergeService service) {
        this.view = view;
        this.service = service;
        executor.allowCoreThreadTimeOut(true);
        deadline.setRepeats(false);
        view.getInputField().addActionListener(e -> submit(false));
        view.getAskButton().addActionListener(e -> submit(false));
        view.getRetryButton().addActionListener(e -> submit(true));
        view.getClearButton().addActionListener(e -> clear());
        view.getStopButton().addActionListener(e -> stop("Cancelled"));
    }

    private void submit(boolean retry) {
        if (pending != null || !service.active() || executor.isShutdown()) return;
        String query = retry ? last : view.getInputField().getText().strip();
        if (query == null || query.isBlank()) return;
        if (query.length() > 500) {
            view.finish("Please use up to 500 characters.",false);
            return;
        }
        if (!retry) {
            last = query;
            lastContext = context;
            view.getInputField().setText("");
            view.appendMessage("You",query);
        }
        List<Integer> snapshot = lastContext;
        long id = ++generation;
        view.loading();
        try {
            pending = executor.submit(() -> {
                try {
                    var answer = service.answer(query, snapshot);
                    SwingUtilities.invokeLater(() -> complete(id,answer));
                } catch (InterruptedException | CancellationException e) {
                    Thread.currentThread().interrupt();
                    SwingUtilities.invokeLater(() -> complete(id,null));
                } catch (RuntimeException e) {
                    System.err.println("Assistant request failed (" + e.getClass().getSimpleName() + ")");
                    SwingUtilities.invokeLater(() -> complete(id,null));
                }
            });
            deadline.restart();
        } catch (RejectedExecutionException e) {
            view.finish("Previous requests are stopping. Retry shortly.",true);
        }
    }

    private void complete(long id, AiConciergeService.Answer result) {
        if (generation != id) return;
        deadline.stop();
        pending = null;
        if (!service.active()) { clear(); return; }
        if (result == null) {
            view.finish("Could not complete your request. Retry.",true);
            return;
        }
        view.finish(result.status(),result.retry());
        view.display(result);
        if (!result.movies().isEmpty()) context = result.context();
        if (!result.retry()) last = null;
    }

    private void stop(String reason) {
        generation++;
        deadline.stop();
        if (pending != null) pending.cancel(true);
        pending = null;
        view.finish(reason,last != null);
    }

    private void clear() {
        stop("Cleared");
        last = null;
        lastContext = context = List.of();
        view.clearChat();
    }

    @Override public void close() {
        clear();
        executor.shutdownNow();
        view.close();
    }
}
