package com.movieticket.util;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PerformanceResourcesTest {
    @Test void saturatedPoolRejectsWithoutRunningWorkOnSwing() throws Exception {
        var queue=new WindowTasks("fixture-",1,1);
        var entered=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        var rejected=new CompletableFuture<Throwable>();
        var ran=new AtomicBoolean();
        try {
            SwingUtilities.invokeAndWait(()->queue.submit(()->{
                entered.countDown();
                return release.await(5,TimeUnit.SECONDS);
            },v->{},rejected::complete));
            assertTrue(entered.await(5,TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(()->{
                queue.submit(()->true,v->{},rejected::complete);
                queue.submit(()->{ran.set(true);return true;},v->{},rejected::complete);
            });
            assertInstanceOf(RejectedExecutionException.class,rejected.get(5,TimeUnit.SECONDS));
            assertFalse(ran.get());
        } finally {
            SwingUtilities.invokeAndWait(queue::close);
            release.countDown();
        }
    }

    @Test void shutdownDiscardsAlreadyQueuedPublication() throws Exception {
        var queue=new WindowTasks("fixture-",1,1);
        AtomicBoolean changed=new AtomicBoolean();
        SwingUtilities.invokeAndWait(()->{
            var task=queue.submit(()->42,n->changed.set(true),e->changed.set(true));
            queue.close();
            assertTrue(task.isDone());
            assertThrows(RejectedExecutionException.class,()->queue.submit(()->1,v->{},e->{}));
        });
        SwingUtilities.invokeAndWait(()->assertFalse(changed.get()));
    }

    @Test void concurrentPostersShareOneDownloadAndPreserveAspectRatio() throws Exception {
        var count=new AtomicInteger();
        var started=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        var bytes=new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(30,60,BufferedImage.TYPE_INT_RGB),"png",bytes);
        ImageLoader.Transport transport = target -> new java.net.URLConnection(target) {
            public void connect() {}
            public java.io.InputStream getInputStream() throws java.io.IOException {
                count.incrementAndGet();
                started.countDown();
                try { if (!release.await(5,TimeUnit.SECONDS)) throw new AssertionError("Unreleased image"); }
                catch (InterruptedException stop) { throw new java.io.InterruptedIOException(); }
                return new java.io.ByteArrayInputStream(bytes.toByteArray());
            }
        };
        String url="https://example.invalid/"+java.util.UUID.randomUUID();
        try (var workers=Executors.newFixedThreadPool(2)) {
            var first=workers.submit(()->ImageLoader.loadImage(url,20,20,transport));
            assertTrue(started.await(5,TimeUnit.SECONDS));
            var other=workers.submit(()->ImageLoader.loadImage(url,20,20,transport));
            release.countDown();
            var image=first.get(5,TimeUnit.SECONDS);
            assertSame(image,other.get(5,TimeUnit.SECONDS));
            assertEquals(10,image.getWidth(null));
            assertEquals(20,image.getHeight(null));
            assertEquals(1,count.get());
        } finally { release.countDown(); }
    }

    @Test void poolIsLazyBoundedAndReturnsResourcesOnClose() throws Exception {
        var settings = new java.util.Properties();
        settings.setProperty("db.url","jdbc:h2:mem:"+java.util.UUID.randomUUID());
        settings.setProperty("db.username","");
        settings.setProperty("db.password","");
        var pool = DatabaseConnection.createPool(settings);
        try (pool) {
            var stats=pool.getHikariPoolMXBean();
            assertEquals(0,stats.getTotalConnections());
            assertEquals(4,pool.getMaximumPoolSize());
            assertEquals(5000,pool.getConnectionTimeout());
            try (var c=pool.getConnection()) {
                assertEquals(1,stats.getActiveConnections());
                c.setAutoCommit(false);
            }
            assertEquals(0,stats.getActiveConnections());
            try (var c=pool.getConnection()) {
                assertTrue(c.getAutoCommit());
                assertEquals(1,stats.getTotalConnections());
            }
        }
        assertTrue(pool.isClosed());
        assertThrows(java.sql.SQLException.class,pool::getConnection);
    }
}
