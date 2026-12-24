package com.movieticket.controller;

import com.movieticket.dao.UserDAO;
import com.movieticket.model.User;
import org.junit.jupiter.api.*;
import javax.swing.SwingUtilities;
import java.sql.*;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

class AuthenticationPerformanceTest {
    private final CountDownLatch entered = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    private final CountDownLatch returned = new CountDownLatch(1);
    private final AtomicInteger calls = new AtomicInteger();
    private final CompletableFuture<AuthenticationController.Result> outcome = new CompletableFuture<>();
    private SQLException problem;
    private String role = "USER";
    private final String supplied = java.util.UUID.randomUUID().toString();
    private final AuthenticationController controller = new AuthenticationController(new UserDAO() {
        @Override public Optional<User> authenticateLookup(String name) throws SQLException {
            assertFalse(SwingUtilities.isEventDispatchThread());
            calls.incrementAndGet();
            entered.countDown();
            try {
                try { assertTrue(release.await(5,TimeUnit.SECONDS)); }
                catch (InterruptedException cancelled) { /* deliberately return a late result */ }
                if (problem!=null) throw problem;
                return Optional.of(new User(1,name,supplied,role));
            } finally { returned.countDown(); }
        }
    });

    @AfterEach void dispose() throws Exception {
        release.countDown();
        SwingUtilities.invokeAndWait(controller::close);
    }

    private void submit(String input) {
        controller.authenticate("fixture",input,result -> {
            if (!SwingUtilities.isEventDispatchThread()) outcome.completeExceptionally(new AssertionError("Off EDT"));
            else outcome.complete(result);
        },outcome::completeExceptionally);
    }

    @Test void constructingControllerDoesNotTouchDatabase() {
        assertEquals(0,calls.get());
    }

    @Test void duplicateLoginDoesNotBlockEdtOrExposePassword() throws Exception {
        SwingUtilities.invokeAndWait(() -> submit(supplied));
        assertTrue(entered.await(5,TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> submit(supplied));
        release.countDown();
        var user=outcome.get(5,TimeUnit.SECONDS).user();
        assertEquals(1,calls.get());
        assertEquals("USER",user.getRole());
        assertNull(user.getPassword());
    }

    @Test void invalidPassword() throws Exception {
        release.countDown();
        SwingUtilities.invokeAndWait(() -> submit("wrong"));
        assertNull(outcome.get(5,TimeUnit.SECONDS).user());
    }

    @Test void deniedRoleCannotCreateSession() throws Exception {
        role="BLOCKED";
        release.countDown();
        SwingUtilities.invokeAndWait(() -> submit(supplied));
        assertNull(outcome.get(5,TimeUnit.SECONDS).user());
    }

    @Test void adminRoleIsPreserved() throws Exception {
        role="ADMIN";
        release.countDown();
        SwingUtilities.invokeAndWait(() -> submit(supplied));
        assertEquals(role,outcome.get(5,TimeUnit.SECONDS).user().getRole());
    }

    private void failWith(SQLException cause) throws Exception {
        problem=cause;
        release.countDown();
        SwingUtilities.invokeAndWait(() -> submit(supplied));
        var ex=assertThrows(ExecutionException.class,()->outcome.get(5,TimeUnit.SECONDS));
        assertSame(cause,ex.getCause());
    }
    @Test void unavailableDatabase() throws Exception { failWith(new SQLNonTransientConnectionException()); }
    @Test void timeoutDoesNotAuthenticate() throws Exception { failWith(new SQLTimeoutException()); }

    @Test void cancellingLoginDiscardsLateResult() throws Exception {
        SwingUtilities.invokeAndWait(() -> submit(supplied));
        assertTrue(entered.await(5,TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(controller::cancel);
        assertTrue(returned.await(5,TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(()->assertFalse(outcome.isDone()));
    }

    @Test void disposalCancelsOutstandingWork() throws Exception {
        SwingUtilities.invokeAndWait(() -> submit(supplied));
        assertTrue(entered.await(5,TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(controller::close);
        assertTrue(returned.await(5,TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(()->assertFalse(outcome.isDone()));
    }

    @Test void catalogPagesAreBoundedWithNoDroppedTail() {
        int offset=0;
        while (offset<544) {
            int end=UserDashboardController.pageEnd(offset,544);
            assertTrue(end>offset && end-offset<=6);
            offset=end;
        }
        assertEquals(544,offset);
        assertEquals(0,UserDashboardController.pageEnd(0,0));
    }
}
