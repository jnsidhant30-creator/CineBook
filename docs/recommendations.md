# CineBook recommendations

Open **Recommended** to switch collections. **Refresh** reloads the local catalog and preferences. A missing Book Now action means the live inventory check did not find a selectable future show for that title. The booking flow checks inventory and prices again.

## Tuning

The JVM property `cinebook.recommendation.weights` accepts eight nonnegative, comma-separated numbers. At least one must be positive. For example, use `-Dcinebook.recommendation.weights=25,20,15,10,10,10,5,5` when launching Java. Invalid settings fall back to those defaults.

| Signal | Default |
| --- | ---: |
| Genre affinity | 25 |
| Similarity to confirmed bookings | 20 |
| Similarity to favorites and watchlist | 15 |
| Language affinity | 10 |
| Catalog rating | 10 |
| Recent local bookings or saved TMDB popularity | 10 |
| Known cast and directors | 5 |
| Release recency | 5 |

The engine divides the weighted sum by the weights of the available signals. A score is for ordering only. Missing data contributes no weight. Cold starts get an extra availability signal. Ties use ascending local movie ID. The first pass for personalized picks favors different genres, series and performers.

The local query considers up to 1,200 movies, with scheduled titles first. Per account, the engine reads up to 150 favorites, 150 watchlist entries, 100 confirmed bookings and 15 recent views. Cancelled bookings do not count. A verified ticket requires both verification fields. Credits come from the existing TMDB details and assistant lookups. No background catalog crawl or model training is required.

**Trending** distinguishes recent CineBook bookings over 30 days from saved TMDB popularity. **Top Rated** requires 50 votes when vote counts are present. **New Releases** covers the last 90 days. **Coming Soon** uses future release dates.

## Caching and verification

Profiles and personalized lists expire after 15 minutes. Public lists and the catalog expire after 30 minutes. Caches are process-local. Changes made in another process may require Refresh. Live show eligibility is checked on every dashboard load. When MySQL is unavailable, previously read public movie metadata can still be displayed in the same session, without private reasons or live booking actions.

Run `mvn test` for the isolated fixtures in `RecommendationTest`, `RecommendationDatabaseTest` and `AssistantTest`. For timing, use an authenticated demo session and measure calls to `RecommendationService.page` with `Category.FOR_YOU`. Clear the cache using `refresh()` before each uncached sample and repeat the same call for a cache hit. Report JVM startup separately. Measure the initial Swing layout and paint on the event dispatch thread separately from background poster downloads.

The list cache key includes the catalog, profile and credits revisions used during ranking. A list is recomputed when an input expires, even when the list itself is younger. Changes to bookings, preferences, saved movies, movie metadata or show inventory invalidate the affected entries. Both dashboard and chat recheck availability before offering booking navigation. The in-memory H2 fixtures are test-only and require no MySQL schema changes.

### Local performance sample, 20 December 2026

Windows, Intel Core i5-13420H (8 cores, 12 logical processors), 15.6 GiB RAM, Microsoft OpenJDK 21.0.13.1, installed application JAR, local MySQL. The catalog held 544 movies and 123 past shows. No show was bookable. The assistant key and startup sync were disabled for the measurements. A demo user was already authenticated. These timings exclude JVM launch, login and asynchronous poster completion.

| Operation | Samples | Median | Range |
| --- | ---: | ---: | ---: |
| Uncached page after Refresh | 6 | 281.2 ms | 178.5–1012.6 ms |
| Cached page including live inventory read | 6 | 154.5 ms | 61.4–221.8 ms |
| Initialized dashboard, cached retrieval and four-card offscreen paint | 9 | 139.4 ms | 95.1–279.5 ms |

The first six pairs alternated uncached and cached reads. Five uncached reads finished within one second and four cached reads within 200 ms. A separate first Swing paint including a cached read took 2174.6 ms before the UI warmed up. Later standalone paints including retrieval took 295.6 and 217.0 ms.

For the dashboard sample, open Recommended, let the first four cards load, then repeat retrieval, display, validation and offscreen painting three times per size. At 1366 × 768 the totals were 279.5, 154.4 and 139.4 ms. At 1600 × 900 they were 120.8, 128.4 and 98.9 ms. The 1920 × 1080 simulation used the dashboard's 1600 × 900 window cap and took 144.1, 95.1 and 159.7 ms. These measurements do not cover a full upcoming schedule or other Windows scaling settings.
