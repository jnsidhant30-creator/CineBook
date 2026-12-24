package com.movieticket.util;

import javax.imageio.ImageIO;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.URL;
import java.net.URLConnection;
import java.util.Map;
import java.util.concurrent.*;
import java.util.LinkedHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.MessageDigest;

/**
 * Utility for loading and caching images from URLs with local disk cache support.
 *
 * Threading: loadImage is blocking — always call from a background thread
 * (e.g. inside a SwingWorker). It MUST NOT be called on the Swing EDT.
 */
public class ImageLoader {

    // Keep scaled and full-size images under the same memory budget.
    private static final Map<String, Image> imageCache = new LinkedHashMap<>(64,.75f,true);
    private static final long PIXEL_LIMIT = 8L * 1024 * 1024;
    private static long pixels;
    private static final Semaphore downloads = new Semaphore(4);
    private static final ThreadPoolExecutor posters = new ThreadPoolExecutor(3,3,20,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(48),Thread.ofPlatform().daemon().name("cinebook-poster-",0).factory());

    private static long size(Image i) { return i == null ? 0 : (long)i.getWidth(null)*i.getHeight(null); }

    private static synchronized void remember(String key, Image image) {
        if (size(image) > PIXEL_LIMIT) return;
        pixels += size(image) - size(imageCache.put(key,image));
        while (pixels > PIXEL_LIMIT || imageCache.size() > 128) {
            var oldest = imageCache.keySet().iterator().next();
            pixels -= size(imageCache.remove(oldest));
        }
    }

    public static Future<?> request(Supplier<Image> work, Consumer<Image> ready) {
        try {
            return posters.submit(() -> {
                Image result;
                try { result = work.get(); }
                catch (RuntimeException unavailable) { result = null; }
                Image value = result;
                if (!Thread.currentThread().isInterrupted()) SwingUtilities.invokeLater(() -> ready.accept(value));
            });
        } catch (RejectedExecutionException busy) {
            SwingUtilities.invokeLater(() -> ready.accept(null));
            return null;
        }
    }

    public static void shutdown() {
        posters.shutdownNow();
        clearCache();
    }
    private static final Map<String, CompletableFuture<Image>> inFlightRequests = new ConcurrentHashMap<>();
    private static final String CACHE_DIR = "cache/posters/";

    private static final int CONNECT_TIMEOUT_MS = 3_000;
    private static final int READ_TIMEOUT_MS = 5_000;

    static {
        posters.allowCoreThreadTimeOut(true);
    }

    public static Image loadImage(String urlStr, int width, int height) {
        return loadImage(urlStr,width,height,URL::openConnection);
    }

    @FunctionalInterface interface Transport {
        URLConnection open(URL url) throws java.io.IOException;
    }

    static Image loadImage(String urlStr, int width, int height, Transport transport) {
        if (urlStr == null || urlStr.trim().isEmpty() || "N/A".equalsIgnoreCase(urlStr.trim())) {
            return null;
        }

        String key = urlStr.trim();
        String cacheKey = generateCacheKey(key, width, height);

        // 1. Check in-memory cache
        Image cached;
        synchronized (ImageLoader.class) { cached = imageCache.get(cacheKey); }
        if (cached != null) {
            return cached;
        }

        // 1.5 Check in-flight requests
        CompletableFuture<Image> future = new CompletableFuture<>();
        CompletableFuture<Image> existing = inFlightRequests.putIfAbsent(cacheKey, future);
        if (existing != null) {
            try {
                return existing.get(12, TimeUnit.SECONDS);
            } catch (InterruptedException stop) {
                Thread.currentThread().interrupt();
                return null;
            } catch (Exception e) {
                return null;
            }
        }

        try {
            synchronized (ImageLoader.class) {
                cached = imageCache.get(cacheKey);
            }
            if (cached != null) { future.complete(cached); return cached; }
            // 2. Check local disk cache
            File cachedFile = new File(CACHE_DIR, cacheKey + ".jpg");
            if (cachedFile.exists()) {
                try {
                    BufferedImage img = ImageIO.read(cachedFile);
                    if (img != null) {
                        remember(cacheKey, img);
                        future.complete(img);
                        return img;
                    }
                } catch (Exception e) {
                    System.err.println("[ImageLoader] Failed to read cached file: " + e.getMessage());
                }
            }

            // 3. Download, scale, and cache
            boolean acquired=false;
            try {
                acquired=downloads.tryAcquire(5,TimeUnit.SECONDS);
                if (!acquired) return null;
                URL url = java.net.URI.create(key).toURL();
                if (!url.getProtocol().equals("https") && !url.getProtocol().equals("http")) return null;
                URLConnection conn = transport.open(url);
                conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                conn.setReadTimeout(READ_TIMEOUT_MS);
                conn.setRequestProperty("User-Agent", "CineBook/1.0");
                BufferedImage originalImg;
                try (var input = conn.getInputStream()) {
                    originalImg = ImageIO.read(input);
                }
                if (originalImg != null) {
                    BufferedImage finalImg = originalImg;
                    if (width > 0 && height > 0) {
                        double ratio = Math.min((double)width/originalImg.getWidth(),(double)height/originalImg.getHeight());
                        int w = Math.max(1,(int)Math.round(originalImg.getWidth()*ratio));
                        int h = Math.max(1,(int)Math.round(originalImg.getHeight()*ratio));
                        finalImg = new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
                        var g2d = finalImg.createGraphics();
                        try {
                            g2d.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                                    java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                            g2d.drawImage(originalImg,0,0,w,h,null);
                        } finally { g2d.dispose(); }
                    }

                    // Save to disk
                    try {
                        Files.createDirectories(Paths.get(CACHE_DIR));
                        ImageIO.write(finalImg, "jpg", cachedFile);
                    } catch (Exception e) {
                        System.err.println("[ImageLoader] Failed to write cache file: " + e.getMessage());
                    }

                    // Save to memory
                    remember(cacheKey, finalImg);
                    future.complete(finalImg);
                    return finalImg;
                }
            } catch (InterruptedException cancelled) {
                Thread.currentThread().interrupt();
            } catch (Exception unavailable) {
                // A missing poster is represented by the card placeholder.
            } finally {
                if (acquired) downloads.release();
            }
            future.complete(null);
            return null;
        } finally {
            future.complete(null);
            inFlightRequests.remove(cacheKey, future);
        }
    }

    public static Image loadImage(String urlStr) {
        return loadImage(urlStr, -1, -1);
    }

    public static Image loadTmdbImage(String posterPath, String size, int targetWidth, int targetHeight) {
        if (posterPath == null || posterPath.isBlank()) return null;
        // Public poster URLs work independently of the authenticated metadata API.
        String base = System.getenv("TMDB_IMAGE_BASE_URL");
        if (base == null || base.isBlank()) base = TmdbConfig.DEFAULT_IMAGE_URL;
        String fullUrl = base + size + (posterPath.startsWith("/") ? posterPath : "/" + posterPath);
        return loadImage(fullUrl, targetWidth, targetHeight);
    }

    public static Image loadTmdbImage(String posterPath, String size) {
        return loadTmdbImage(posterPath, size, -1, -1);
    }

    public static Image loadMoviePoster(com.movieticket.model.Movie movie, String tmdbSize, int width, int height) {
        if (movie == null) return null;
        
        if (movie.getTmdbPosterPath() != null && !movie.getTmdbPosterPath().isBlank()) {
            Image tmdbImg = loadTmdbImage(movie.getTmdbPosterPath(), tmdbSize, width, height);
            if (tmdbImg != null) return tmdbImg;
        }
        
        if (movie.getPosterUrl() != null && !movie.getPosterUrl().isBlank() && !"N/A".equalsIgnoreCase(movie.getPosterUrl())) {
            return loadImage(movie.getPosterUrl(), width, height);
        }
        return null;
    }

    public static Image loadMoviePoster(com.movieticket.model.Movie movie, String tmdbSize) {
        return loadMoviePoster(movie, tmdbSize, -1, -1);
    }

    private static String generateCacheKey(String url, int width, int height) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            md.update(url.getBytes());
            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            if (width > 0 && height > 0) {
                sb.append("_").append(width).append("x").append(height);
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(url.hashCode()) + (width > 0 ? "_" + width + "x" + height : "");
        }
    }

    public static synchronized void evict(String urlStr) {
        if (urlStr != null) {
            String keyRaw = generateCacheKey(urlStr.trim(), -1, -1);
            pixels -= size(imageCache.remove(keyRaw));
        }
    }

    public static synchronized void clearCache() {
        pixels = 0;
        imageCache.clear();
    }
}
