package com.movieticket.util;

import javax.swing.SwingUtilities;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Owned by a single window on the EDT. No caller-runs fallback on overload. */
public final class WindowTasks implements AutoCloseable {
    private final ThreadPoolExecutor workers;
    private final Set<Future<?>> pending = new HashSet<>();
    private boolean closed;

    public WindowTasks(String name, int threads, int queue) {
        workers = new ThreadPoolExecutor(threads, threads, 20, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(queue), Thread.ofPlatform().daemon().name(name, 0).factory());
        workers.allowCoreThreadTimeOut(true);
    }

    public <T> Future<T> submit(Callable<T> work, Consumer<T> success, Consumer<Throwable> failure) {
        if (closed) throw new RejectedExecutionException("Window closed");
        var task = new FutureTask<T>(work) {
            @Override protected void done() {
                SwingUtilities.invokeLater(() -> {
                    pending.remove(this);
                    if (closed || isCancelled()) return;
                    try {
                        success.accept(get());
                    } catch (ExecutionException e) {
                        failure.accept(e.getCause());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        failure.accept(e);
                    }
                });
            }
        };
        workers.purge();
        pending.add(task);
        try {
            workers.execute(task);
        } catch (RejectedExecutionException busy) {
            task.cancel(false);
            failure.accept(busy);
        }
        return task;
    }

    @Override public void close() {
        closed = true;
        pending.forEach(f -> f.cancel(true));
        pending.clear();
        workers.shutdownNow();
    }
}
