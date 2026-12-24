# CineBook startup and login performance

Measurements taken on 20–21 December 2026. The Phase 2 baseline is local commit `33e936f`. Phase 3 runs on `feature/phase-3-performance`.

## What changed

The original main method installed two look and feels, enumerated Windows fonts, started a movie count and possible seed, and queued an animated login. Each window decoded the same icon six times. A SwingWorker slept for 400 ms before calling the database and checking the password on the Swing event dispatch thread (EDT). A 600 ms fade then delayed dashboard construction. All eleven customer panels, notification table checks and AI controllers were initialized together. Six database calls preceded construction of up to 90 cards and their poster workers.

The revised startup reads the saved theme, installs FlatLaf once and presents usable fields immediately. The login uses small vector icons, asynchronously decoded branding and a reusable static background. The dashboard loads the bundled icon fonts in a worker. The new icon code leaves painting and Swing updates on the EDT. Inactive windows stop repainting the animated background. First-run seed and catalog synchronization run after local dashboard content, subject to the existing startup-sync setting.

The customer login starts a single connection warm-up when the window opens. Each submission still looks up the current account with a parameterized query and verifies the supplied password. The login controller retains the five-failure throttle, the existing BCrypt cost of 12, legacy password compatibility, role checks and audit events. The current users table has no separate status column. Only USER and ADMIN roles qualify. Clear cancels the request. A generation check discards late results, and closing the window shuts down its worker. The worker result contains a password-free user.

One process-scoped HikariCP 5.1 pool serves the configured MySQL database. It allows zero idle connections and up to four physical connections, with a 5 s acquisition limit, 1.5 s validation timeout, 4 s driver connect timeout, 15 s socket timeout and 60 s idle timeout. It closes on JVM shutdown. These are individual limits, not an end-to-end login deadline. In-memory test databases use their own connections. No credentials or server settings changed.

The customer dashboard registers navigation before loading movies and opens other cards on demand. Local show eligibility and the first released titles take priority. The remaining four sections load separately from the first section, each with up to 18 records. Six cards are added per page. The separate recommendation cache remains in use. Booking history now joins shows, movies, theatres, seats, payments and refunds for the signed-in user in a single query. The wallet and review eligibility load in the background. Window-owned queues reject overload without running work on the EDT and are cancelled during logout.

Only painted catalog cards request posters. Three poster workers share a bounded queue, up to four concurrent downloads, request coalescing and the existing disk cache. The in-memory cache has limits of 128 entries and 8,388,608 pixels (about 32 MiB for four-byte pixels, excluding overhead and references retained by visible views). Public TMDB poster paths no longer require an API credential. New thumbnails preserve aspect ratio. Old cached images were left alone.

## Measurement conditions

Windows 11 x64, Intel Core i5-13420H with 8 cores and 12 logical processors, 15.6 GiB RAM, local MySQL. The last catalog check counted 544 movies and 123 shows with no future show. The shortcut uses the packaged Java 21.0.12 runtime. Internal probes used Microsoft OpenJDK 21.0.13.1 and Maven 3.9.16 with default JVM heap options. No forced collection, disk-cache purge, reboot or priority changes. Startup sync was disabled for measurements to keep the catalog intact. No provider requests were needed for sign-in. The Java probe processes cleared the AI and metadata key environment variables. Poster disk cache and normal network access remained available.

The Windows series uses three fresh processes per build. A PowerShell stopwatch wraps the existing shortcut. Process time comes from the matching window-owning process start timestamp. The external endpoint is the first visible CineBook login title and responding window. It cannot prove that the fields have painted. The first launch is process-cold, with unknown OS cache state. The next two launches are warm-OS repeats. A reboot-cold start was not measured.

Each independent Java series uses three fresh JVMs per build. Temporary source copies with monotonic timing calls run ahead of the packaged JAR on the class path. No probes are in the installed JAR. First paint means the login frame paint returned. Ready means the next EDT callback with enabled login controls after the original intro animation or the revised first paint. The existing demo customer is submitted immediately. Authentication ends at password verification. These demo timings do not establish the cost of a BCrypt login. Connection setup was measured through first statement preparation before and through first pooled borrow after. The revised connection warm-up overlaps login, so these durations cannot be added together.

Shell timing ends at the first dashboard paint. Content timing ends on the EDT after the first card batch has been added. Poster time ends at the first successful card image callback. The four-second settled sample captures used Java heap and live Java threads, including JVM support threads. It is neither a retained heap measurement nor a long-term leak test. The original connection count is the number of opens from startup through this sample. With pooling we also observed open physical connections at the sample. Sidebar navigation measures a card switch through the next EDT turn. Theme switching measures the synchronous look-and-feel update. Neither includes all subsequent repaints. Times vary with Windows scheduling and disk caches. Samples are too few for meaningful p95 estimates.

## Results

Times are milliseconds. Ranges show the minimum and maximum. Percentages compare medians where the endpoints are comparable. CPU load readings in follow-up checks reached 93–100%. These observations describe this workstation during testing and do not isolate the effect of each change.

### Desktop shortcut

| Endpoint | Phase 2 | Phase 3 | Change |
| --- | ---: | ---: | ---: |
| First fresh process to responding window, one observation | 8690 | 5078 | 41.6% lower |
| Repeat launches to responding window, two observations | 9970.5 (7128–12813) | 6174.5 (3813–8536) | 38.1% lower |
| Shortcut to process creation, all three | 679 (375–1065) | 1214 (566–1881) | 78.8% higher |
| Shortcut to visible login title, all three | 8683 (7127–12813) | 5073 (3813–8534) | 41.6% lower |
| Shortcut to responding window, all three | 8690 (7128–12813) | 5078 (3813–8536) | 41.6% lower |

The first trial includes launcher overhead. The two repeat trials are fresh JVMs with potentially warm OS caches. The application missed both launch targets. A separate intermediate build yielded 2399, 1537 and 1389 ms. Those runs are excluded from the final figures because the installed code changed.

### Alternating Java runs

The three pairs ran in Phase 2 / Phase 3, Phase 3 / Phase 2, then Phase 2 / Phase 3 order. A smaller number means less time, memory or work. Each interval was computed within its own run before taking medians.

| Endpoint | Phase 2 | Phase 3 | Median change |
| --- | ---: | ---: | ---: |
| Theme initialization | 4723 (2641–5244) | 1129 (1096–1905) | 76.1% lower |
| Java probe entry to login paint | 11377 (10068–11904) | 3479 (2632–3976) | 69.4% lower |
| Paint to enabled controls | 375 (329–613) | 56 (42–94) | 85.1% lower |
| Java probe entry to interactive login | 11707 (10682–12280) | 3522 (2688–4071) | 69.9% lower |
| First database setup, endpoints differ | 2947 (1700–3785) | 2228 (1628–3121) | — |
| User query and mapping | 151 (102–184) | 97 (97–288) | 35.8% lower |
| Password check on demo account | 1 (0–25) | 2 (1–10) | — |
| Submit to password checked | 3690 (2307–4476) | 1907 (1313–2602) | 48.3% lower |
| Sidebar construction | 52 (33–135) | 28 (24–53) | 46.2% lower |
| Password checked to dashboard paint | 4918 (4303–6254) | 989 (846–1212) | 79.9% lower |
| Dashboard paint to first batch | 2579 (2387–2669) | 413 (384–663) | 84.0% lower |
| Password checked to first batch | 7497 (6690–8923) | 1402 (1230–1875) | 81.3% lower |
| First batch to first poster | No callback | 385 (347–395) | — |
| First recommendation retrieval | 793 (382–945) | 859 (327–987) | 8.3% higher |
| Repeated recommendation retrieval | 56 (42–94) | 44 (15–57) | 21.4% lower |
| First switch to Recommended | 119 (118–133) | 599 (243–620) | 403.4% higher |
| Theme switch | 527 (507–1124) | 116 (106–129) | 78.0% lower |
| Login heap (MiB) | 23 (21–24) | 15 (14–17) | 34.8% lower |
| Settled heap (MiB) | 49 (38–52) | 40 (38–41) | 18.4% lower |
| Live Java threads | 24 | 27 | 12.5% higher |
| Connection requests | 17 | 16 | — |
| Physical connections open at sample | Unmeasured | 2 | — |
| EDT connection requests | 4 | 0 | 100.0% lower |

The original 17 connection requests each opened a physical connection. The 16 Phase 3 requests were pooled borrows. Two connections were open at the sample, which is different from counting cumulative opens. No startup-through-dashboard connection requests ran on the EDT in the revised runs. Other legacy screens were outside this measurement. The original build produced no successful card poster callback with the provider key environment variables cleared.

### Variability and remaining costs

An earlier series measured each build separately. Its medians give a useful check against the paired results.

| Endpoint | Phase 2 | Phase 3 |
| --- | ---: | ---: |
| Interactive login | 4220 | 4847 |
| Submit through password check | 1348 | 3525 |
| Dashboard paint | 2998 | 1095 |
| First batch from verification | 4983 | 1526 |
| Cached recommendations | 73 | 21 |
| First switch to Recommended | 88 | 401 |
| Settled heap (MiB) | 54 | 42 |

Dashboard loading and sampled heap improved in both series. Startup and authentication moved in opposite directions between series. Scheduling, first-time Swing initialization and the first physical connection remain important sources of delay. Submitting immediately can queue the lookup behind warm-up. The initial Recommended view now pays the cost of constructing its Swing controls on first access. First navigation missed the 200 ms goal in both series. Moving that work back into dashboard construction would add to shell latency. The pool and background work also cost three extra live threads at the sample.

Paired medians met the targets for first movie content, repeated recommendation retrieval and theme switching. One paired first-content run exceeded 1.5 s. The 1 s sign-in and 500 ms dashboard shell targets remain unmet. Sign-in security settings and JVM heap settings were unchanged.

## Reproduction

Use a dedicated PowerShell process from the repository root on the same computer. Close CineBook normally before measuring the shortcut. The shortcut script checks the existing target and only closes the matching login windows it starts. The internal script compiles timing copies against the current Maven output under an ignored cache directory. It requires the existing demo account in a local test environment, performs normal audited logins, switches the theme and restores it. It does not install, create or reset accounts. Do not run the demo probe against a shared production database.

```powershell
mvn clean compile
mvn test
mvn package
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\tools\performance\measure-shortcut.ps1 -Count 3
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\tools\performance\measure-internal.ps1 -DemoLogin -Count 3
```

The shortcut measures the installed distribution. Confirm its JAR matches the intended build before comparing. The internal script targets Phase 3 source markers. The historical Phase 2 traces used equivalent markers in the original source, including the end of its login animation and preparation of its first SQL statement. Use separate build directories for historical comparisons. The timing helpers are outside the application and the Maven test suite. For reliable tail latency estimates, collect a larger series on a quiet machine and record CPU load, cache state and driver version.

## Verification scope

* The original 83 tests passed before the local checkpoint. The final Maven test and package runs each passed 98 tests with no skips, failures or errors.
* The existing Windows shortcut opened the installed login window. The installed JAR was also exercised in a separate visible Swing process against local MySQL. Checks included invalid and valid sign-in, Enter, the first movie batch and posters, Show More, Bookings, Watchlist, recommendation refresh, local chat, theme changes, logout and a second login. Login auditing remained enabled.
* A JVM class initialization trace for a failed sign-in showed LoginFrame initialization without the dashboard or the traced AI, trailer and metadata services. A separate process with missing database settings returned to login without establishing a session. This did not interrupt the MySQL service.
* An isolated H2 Swing fixture covered adding a favorite and watchlist entry, movie details, similar movies, show selection and the seat map. No real upcoming screening was available. No payment or production booking was attempted.
* Reboot-cold startup, physical network disconnection, live administrator sign-in, a live MySQL outage, and long-duration heap retention remain unverified.
