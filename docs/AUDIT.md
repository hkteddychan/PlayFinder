# PlayFinder — Audit, UI/UX Review & Verification

Updated 2026-11-27 (after the EGM goldfish review cycle), with a
2026-12-11 addendum in §7 (formal/ops/drift audit line). This supersedes the
earlier audits.

## 1. Verification evidence

| Command | Result |
|---|---|
| `.\gradlew.bat test assembleDebug bundleRelease --no-daemon` | **BUILD SUCCESSFUL** |
| Unit tests | **23 tests, 0 failures** |
| Debug APK | `app/build/outputs/apk/debug/app-debug.apk` |
| Signed AAB | `app/build/outputs/bundle/release/app-release.aab` |
| CI | `.github/workflows/android-apk.yml` (unit tests + debug APK on push) |

Test breakdown (`app/build/test-results/testDebugUnitTest`):

- `core/FilterEngineTest` — 9 (district, time range, availability, sort, prime
  time, heatmap, distance, malformed time x2)
- `core/ReleaseDetectorTest` — 6 (baseline, 0→n release, n→m release, n→m
  decrease, unchanged, brand-new session)
- `alerts/WatchlistTest` — 2 (expiry semantics, 64-bit epoch regression)
- `data/LcsdRecordTest` — 3 (parse, empty, null tolerance)
- `data/remote/MoshiAdapterTest` — 3 (slot JSON, activity JSON, null columns)

## 2. Defects found and fixed

### Runtime defects (found by the first audit)

| Defect | Fix |
|---|---|
| Push expiry stored as `Int` → epoch millis wrapped, push never activated | `longPreferencesKey("push_until_epoch")`; regression test |
| Activities never loaded (Room flow never collected) | `ActivitiesViewModel` derives `visible` from the Room query |
| Duplicate slot rows on every refresh | Unique composite index + transactional `replaceSport` (schema v3 at the time; the schema is now v4) |
| `POST_NOTIFICATIONS` never requested | Runtime permission card + launcher |
| `MobileAds.initialize()` never called → **no ad could ever load** | Initialised in `PlayFinderApp.onCreate` |
| Rewarded ad could hang on "loading" | `onAdFailedToShowFullScreenContent` + `try/catch` always resume |
| Stale UI (plain getters over a non-collected flow) | `combine(...).stateIn(...)`; screens collect `StateFlow`s |
| Collector leak on sport switch | `observeJob?.cancel()` before re-collecting |
| Non-2xx HTTP silently showed "no results" | Repositories throw; the UI shows a friendly error + retry |
| Cache clear deleted the open Room file | `SettingsViewModel` + DAO `clearAll()` |
| `proguard-rules.pro` empty with R8 on | Explicit keep rules for Moshi, Retrofit, Room, WorkManager |
| HTTP logging active in release builds | Level `NONE` unless `BuildConfig.DEBUG` |
| Release signing silently produced an unsigned bundle | The build fails with an explicit message when `keystore.properties` is missing |
| No `ads.txt` in the app assets | `app/src/main/assets/ads.txt` |

### Review-cycle defects (found by the EGM goldfish reviewers)

| Defect | Fix |
|---|---|
| WorkManager was initialised by AndroidX Startup before Hilt injected the worker factory, so `SlotPollWorker` could never be constructed — push never fired | The default initializer is removed in the manifest and `WorkManager.initialize(this, workManagerConfiguration)` runs in `PlayFinderApp.onCreate` |
| Release events were read oldest-first and filtered after the limit, so unmatched rows starved every later release | Newest-first ordering, the watchlist predicate applied before the limit, 24-hour pruning of unmatched events |
| A release was deleted even when the notification could not be posted (no notification permission) | `notifyRelease` returns `Boolean`; only posted or already-booked events are cleared |
| The event primary key was the session identity with `IGNORE`, so a second release was swallowed and the count went stale | `REPLACE` semantics, so the newest count wins |
| The worker announced sessions that had been booked again in the meantime | The current availability is re-read from the cache before the notification goes out |
| `Result.retry()` with no cap turned an offline device into an endless backoff loop | At most three attempts, then the poll gives up until the next period |
| Running multi-week programmes were invisible because the query filtered on `startDate >= from` | The query is now `startDate <= :to AND (endDate = '' OR endDate >= :from)` |
| The push filters lacked weekday, time window and the five-venue cap | Added to `WatchlistStore`, the worker predicate and the Notifications screen |
| Quiet hours did not exist | Added to the store, the worker and the screen |
| Activity registration period was dropped although the feed has it | `ENROL_START_DATE` / `ENROL_END_DATE` added to the DTO, entity and card |
| Activity date range was pinned to today | `ActivityRange` (由今日起 / 7 日 / 30 日) pushed into the SQL query |
| Search recomputed on every keystroke | 300 ms debounce in both ViewModels |
| Date chips offered 14 days while the feed publishes ~8 | The chips now come from the dates present in the cache |
| Notification ids overwrote each other (`sport.hashCode()`) | One id per session, derived from the session key |
| The first poll flooded the notification shade | A first snapshot only establishes the baseline |
| `MobileAds.initialize()` was never called → **no ad could ever load** | Initialised in `PlayFinderApp.onCreate` |
| `FilterEngine` was in `ui` but needed by the poller | Moved to `core/`, with `ReleaseDetector` alongside |
| The spec and the plan described an app that does not exist | Both re-baselined (see `docs/designs/`) |
| `PRIVACY.md` claimed ntfy delivery | Corrected to device-local polling |
| No package contracts existed | A `README.md` contract per package (Interface / Invariants / Side Effects) |

## 3. UI/UX changes (research-driven)

The `github.com/topics/user-interface` page lists desktop/terminal toolkits
only, so patterns came from **Now in Android**, **JetNews** and Material 3.

| Change | Why |
|---|---|
| Home chrome reduced to sport chips + search + one “篩選” button with a count badge; dates/district/time/sort moved into a `ModalBottomSheet` | Four stacked filter rows ate ~200dp before any content |
| Active-filter chips with one-tap removal | Filters were applied but invisible |
| Distinct skeleton / first-sync / no-results / error / offline states | Previously one string, with raw exception text |
| Pull-to-refresh replaces the floating button | Refresh is discoverable; the FAB covered the last row |
| “更新於 X 分鐘前” + offline banner | Users can tell live data from stale cache |
| Heatmap: 12 two-hour buckets, hour labels, 少→多 legend, tap to filter, per-cell content description | 24 cells at 360dp were ~12dp wide and unreadable |
| Slot row: venue truncates with ellipsis, time on its own line, availability pill with icon + text (“3 位” / “滿額”), separate overflow icon | Six fields concatenated into a 3-line wrap |
| Material icons + `contentDescription` | Emoji are announced as “round pushpin” by TalkBack |
| Real dark theme (dynamic colour on Android 12+, `values-night`) | The app was light-only |
| 通知 and 設定 are now separate screens | Both tabs previously rendered the same screen |
| Long-press a session → watch its sport, district and venue (max five venues) | The watchlist was undiscoverable |
| Settings: cache counts, confirmation dialog, snackbar result | A destructive action ran without confirmation |
| Search text survives rotation (`rememberSaveable`) | The typed query was lost |

## 4. Known limitations

1. **AdMob test IDs** are still in place. Replace before release or the build
   violates AdMob policy.
2. **The upload keystore** is the generated `playfinder-release.jks`. Replace
   it and back it up.
3. Push polling is subject to Doze/App Standby; 15 minutes is a floor.
4. The poller refreshes only watched sports in the background.
5. The entitlement is device-local: reinstalling or switching device loses it.
6. No per-session booking URL exists in SmartPLAY, so a session opens the
   SmartPLAY home page.
7. No instrumented tests; the `androidTest` dependencies are declared but
   unused. The Room schema, the DAOs, the poller, the ad gate, the deep link
   and all three ViewModels have no automated coverage.
8. Full i18n is not done: the UI copy is Cantonese/Chinese.

## 5. Formal verification

`docs/formal/PlayFinder.lean` (Lean 4) states the grant-expiry and
list-length lemmas. It is **not compiled by CI** — no Lean toolchain is
pinned in the repository — so it is a written specification of the invariants
rather than a machine-checked proof. It models `pushActive` with the
`enabled` flag, and availability as "open"/"full"; it does not model the
colour scheme itself.

TLA+ is intentionally omitted: the app has no concurrent protocol; the only
background actor is a single periodic worker, whose safety property is the
expiry invariant described above.

Since the 2026-12-11 sync (§7) the same file also models the server poller
pipeline — diff classification, WAF latch backoff, sequence allocation and
cycle phases — against `poller/diff.py`, `poller/gate.py`, `poller/seq.py`
and `poller/cycle.py`. The poller is concurrent (gate lock, worker threads),
so the earlier "no concurrent protocol" note now applies to the Android app
only; the Lean model covers the poller's sequential safety invariants, not
thread interleavings.

## 6. Release checklist

1. Replace the test AdMob app id and rewarded unit id.
2. Replace and back up the upload keystore.
3. Play Console: privacy policy URL (`PRIVACY.md`), data safety (the app
   collects nothing; the ad SDK processes the advertising ID), content rating
   12+, ads disclosure.
4. Test on a physical API 33+ device: grant push, background the app, confirm
   a notification, and confirm no duplicate alerts.

## 7. Addendum 2026-12-11 — formal / ops / drift audit line

Scope of this pass (directory-locked): `docs/formal/`, `ops/`,
`fetch_data.py`, this file and `docs/designs/2026-11-27_DRIFT_REPORT.md`.
`poller/`, `web/`, `worker/`, `android/`, `tests/` and `verification/` were
read only. Label: TeddyM3HelenBot.

### Module boundaries (current, verified against the tree)

| Area | Owns | Boundary evidence |
|---|---|---|
| `poller/` | Server fetch/diff/gate/seq/notify, SQLite state | Pure `diff.py` (no IO); `cycle.py` owns cross-cutting rules R15/R21/R24/R25/R37; `gate.py` is the single serialised fetch point; `seq.py` never speaks R2 S3 directly, only the Worker `/seq` route |
| `worker/` | Cloudflare mirror, data commits, `/seq` route | `wrangler.toml` name `smartplay-live-mirror` (current deployment name, not drift); secrets via `env.*` only |
| `web/` | Pages site | Canonical/OG URLs and `DATA_BASE` all point at `PlayFinder` (see URL drift below); data read from the `data` branch raw URL |
| `android/` | PlayFinder app | `com.playfinder.app`; device-local polling, no server push |
| `ops/` | systemd units for the poller | Units reference `/opt/smartplay` (WorkingDirectory, `.env`, venv); no secrets in unit files |
| `docs/formal/` | Lean invariant specification | Not compiled by CI; written spec, see §5 |
| `verification/` | Guardrails + feature checks | `check_guardrails.py`: web gzip budget + banned-annotation scan over `poller/`, `worker/`, `web/`, `android/app/src/main/` |

### Old URL drift (PR #58) — resolved in code

The pre-rename URLs no longer appear in production code. Evidence at this
audit: `web/index.html` canonical, `og:url`, `og:image`, `twitter:image`
and `APP_URL` are all `https://hkteddychan.github.io/PlayFinder/…`;
`DATA_BASE` is `https://raw.githubusercontent.com/hkteddychan/PlayFinder/data/`;
`docs/RUNBOOK.md` and the head of `docs/VERIFICATION.md` use the same
Pages URL; the Worker is reached as `smartplay-live-mirror.teddy-spot.workers.dev`
(current deployment name in `worker/wrangler.toml`). No `smartplay-live`
string remains in `ops/`, `fetch_data.py` or `docs/formal/`. Remaining
mentions are historical/design records (`docs/ARCHITECTURE.md` D1 snapshot
dated 2026-12-05, `docs/DATA_SPLIT.md` transition table, the dated
2026-12-10 rows at the foot of `docs/VERIFICATION.md`, and the November
rebuild specs) — those files are outside this pass's directory lock and are
recorded here as documentation drift for their owners, not code drift.
The PR number itself could not be re-verified from a depth-1 clone; the
resolution claim rests on the code evidence above.

### ops/ audit findings (fixed in this pass)

- `smartplay-poller.service`: `Restart=always` + fixed `RestartSec=5` was
  bounded only by the start limit (5 starts / 300s, then `OnFailure`
  alert). Added exponential restart backoff (`RestartSteps=5`,
  `RestartMaxDelaySec=300`; systemd 254+, ignored harmlessly by older
  systemd) so a crash loop backs off before it trips the start limit.
- Both units had `After=network-online.target` without `Wants=`, which does
  not pull the target in; added `Wants=network-online.target` to both.
- `smartplay-alert@.service` had no start timeout; curl was bounded by
  `--max-time 10` only. Added `TimeoutStartSec=30`. No `Restart=` on the
  oneshot alert is correct and unchanged.
- Added `NoNewPrivileges=true` and `PrivateTmp=true` to both units.
- Already correct, unchanged: `MemoryMax=1G`, `CPUQuota=150%`,
  `TimeoutStopSec=120` (covers one 60s cycle plus notify drain; SIGTERM
  only sets a stop event, `poller/main.py` R50), `KillSignal=SIGTERM`,
  `User=ubuntu`, `WorkingDirectory=/opt/smartplay` matching the
  `DB_PATH`/`COOKIES_PATH` defaults in `poller/config.py`, poller
  `EnvironmentFile` required vs alert `EnvironmentFile=-` optional, and no
  hardcoded secrets or old project name in either unit. The Telegram token
  reaches the alert unit only via `/opt/smartplay/.env`; it appears in the
  Bot API URL path because that API requires it there.
- `systemd-analyze verify` (systemd 255) accepts both units; its only
  complaint on the audit VM is that `/opt/smartplay/venv/bin/python` does
  not exist there, which is the deployment path, not a unit error.

### fetch_data.py hardening (fixed in this pass)

- Writes were direct `open(..., 'wb')` to `data/<dataset>.json` and
  `data/meta.json`: an interrupted run could leave a truncated file that
  the next commit would publish. Both now write a temp file in the same
  directory, fsync, then `os.replace` (atomic), with temp cleanup on
  failure. A failed dataset keeps its previous complete file.
- The request advertised `Accept-Encoding: gzip` but urllib never
  decompresses, so a gzipped response would have failed JSON decoding.
  The response is now decompressed when `Content-Encoding: gzip` is set.
- Payload shape is validated (must be a JSON list) before writing, so an
  error-shaped 200 response cannot overwrite good data.
- `meta.json` now records `failed_datasets` so a partial mirror is visible
  in the data itself. Exit behaviour is unchanged (the Actions job still
  succeeds and commits what changed); making the job fail on partial data
  is a workflow decision for the workflow owner.
- Already correct, unchanged: 120s HTTP timeout, 3 attempts with 5s delay
  per dataset, per-dataset exception isolation. The User-Agent no longer
  carries the old project name.

### Formal spec sync (this pass)

`docs/formal/PlayFinder.lean` previously modelled only Android invariants.
It now also models the poller pipeline, with rule numbers matching the
Python sources: diff classification (`new`/`inc`/`dec`, unchanged emits
nothing, `gone` requires `before > 0`), notification filtering (only
`new`/`inc` notify; sale7 re-labelling never notifies), dataset isolation
(R21: a failed sport emits no events), the WAF latch ladder
90/150/240/300 with its cap and safe-mode cycle doubling (R15), sequence
block allocation with no overlap, never-backwards counter and the
1000-number degraded skip (R24/R58), and the cycle phase machine
(fetch → diff → allocate → persist → notify, latch aborts before any
write). No Lean toolchain was available on the audit VM, so the file was
not machine-checked in this pass; it remains a written specification
until a toolchain is pinned.
