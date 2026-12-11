# PlayFinder — Monorepo ARCHITECTURE

> 狀態：現況文件，描述 `main` 上面已經落地嘅系統，唔係設計提案。
> 最後核實：2026-12-11（對照當日 `main` 代碼逐項核實；未能由代碼核實嘅事項會寫明「未核實」）。
> 相關文件：`docs/RUNBOOK.md`（操作）、`docs/AUDIT.md`（審計）、
> `docs/designs/DESIGN_SYSTEM.md`（設計系統）、`docs/DATA_SPLIT.md`（數據分家背景）、
> `DEV_WORKFLOW.md`（多 Bot 目錄邊界）。

## 1. 系統全貌

PlayFinder 係一個 monorepo（`hkteddychan/PlayFinder`，public），將康文署 SmartPLAY
開放數據變成場地空檔資訊，經三個用戶端俾人用：Web 網站、Android App、Telegram 通知。
數據有兩條獨立線：

- **公開數據 mirror**：Cloudflare Worker 每分鐘拉 LCSD 數據，commit 入 repo
  （`main` 同 orphan `data` branch 雙寫），Web 同 Android 讀 `data` branch。
- **Server 端監察**：Python poller 直接打同一 LCSD API，diff 出新釋放時段，
  經 Telegram 主動通知。唔寫 repo，同 mirror 線互不依賴。

```text
LCSD open-data API
 ├─ worker/ (Cloudflare, cron */1) ──commit──> main + data branch (data/*.json)
 │                                              ├─ web/ (Pages + Cloudflare static)
 │                                              └─ android/ (Room cache + WorkManager)
 └─ poller/ (systemd, 60s cycle) ──diff/gate/seq──> Telegram 通知
fetch_data.py：獨立 mirror 腳本（手動／後備），原子寫入 data/*.json + meta.json
```

## 2. 目錄結構（現況）

```text
PlayFinder/
├── web/            # index.html（單檔，gzip 上限 22,556 bytes）、privacy/、ads.txt
├── android/        # Kotlin + Compose App（namespace com.playfinder.app）
├── worker/         # Cloudflare Worker mirror（smartplay-live-mirror）
├── poller/         # Python poller（main/cycle/fetch/parse/diff/gate/seq/notify/db/config）
├── ops/            # systemd units（smartplay-poller.service、smartplay-alert@.service）
├── fetch_data.py   # 獨立數據 mirror 腳本（原子寫入、gzip、payload 驗證）
├── data/           # mirror 寫入嘅 feed JSON（main 上仍有，雙寫過渡期）
├── tests/          # pytest（poller、fetch_data 等）
├── verification/   # guardrails、live 驗收、features 規格
├── docs/           # 本文件、RUNBOOK、AUDIT、DATA_SPLIT、designs/、formal/
└── .github/workflows/  # guardrails、Pages、Android APK、worker deploy 等
```

舊文件提過嘅 `esp32/` 目錄而家唔喺 repo 入面；firmware 現況未由本 repo 代碼核實，
唔好假設佢仲喺度。

## 3. 各組件

### 3.1 `web/` — 網站

- 單檔 `web/index.html`，無外部 CSS/JS 框架，gzip 必須嚴格低於 22,556 bytes
  （`verification/check_guardrails.py` 強制）。
- 數據讀 `data` branch：`DATA_BASE = https://raw.githubusercontent.com/hkteddychan/PlayFinder/data/`，
  再加 `data/<file>.json`（包括 `data/changes.json` 判斷「新釋放」）。
- 介面（2026-12-11 設計系統升級，PR #62）：Venue Cards 預設視圖、狀態膠囊
  （新釋放／有位／少量／已滿，文字＋顏色雙訊號）、卡片／表格切換、收藏同常用地區
  快捷列（`localStorage`）、sticky 玻璃篩選列、skeleton shimmer 載入佔位。
- 深色模式：CSS 變數，`:root` 係 light，`@media (prefers-color-scheme: dark)` 覆寫；
  色票跟 `docs/designs/DESIGN_SYSTEM.md`（Sports Emerald + Slate）。
- 部署兩條路並存：GitHub Pages（`.github/workflows/update-data.yml`，`web/**` 或
  `data/**` 有 push 觸發，stage `web/` 做 root）同 Cloudflare Workers Builds 靜態站
  （repo root `wrangler.toml`，name `playfinder`，assets `web/`）。
- 對外 URL：`https://hkteddychan.github.io/PlayFinder/`。

### 3.2 `android/` — Android App

- Kotlin + Compose、Hilt、Room、WorkManager；`namespace com.playfinder.app`。
- 視覺跟設計系統：Material 3 Emerald/Slate light/dark schemes
  （`ui/theme/Theme.kt`、`res/values/colors.xml`、`values-night/themes.xml`），
  `ElevatedCard` 卡片、狀態標籤、空狀態排版；`dynamicColor` 預設關，品牌色優先。
- 輪詢架構三件套：
  - `alerts/PollRetryPolicy.kt`：決定失敗輪詢值唔值得 WorkManager retry——
    IO／HTTP／畸形 JSON 等瞬時錯誤先 retry，上限 3 次，cancellation 永不 retry。
  - `data/local/BaselineStore.kt`：用 DataStore 記住邊啲運動已有 baseline 快照，
    冷啟動第一份快照唔誤報新釋放，之後真空快照都算 baseline。
  - `data/remote/LenientAdapters.kt`：寬容 Moshi adapters，上游數字／字串型別
    唔穩定時安全 coercion，單格壞數據唔會拖冧成份快照。
- 出品：CI `android-apk.yml`（unit tests、debug APK、R8 release smoke、signed
  release 如有 signing secrets）、`android-apk-release.yml`（debug APK 發布去
  stable Release tag `app-debug`）。Release signing secrets 只經 CI secret 注入，
  `keystore.properties` 永不 commit。

### 3.3 `worker/` — Cloudflare Worker mirror

- `worker/worker.js` + `worker/wrangler.toml`，name `smartplay-live-mirror`
  （部署名，唔係舊 repo 殘留），cron `* * * * *` 每分鐘 fire。
- 行為：commit lock（上次 commit ＜150s → skip）防重疊；5 個場地 dataset 每輪跑，
  `activity-prog` 每 15 分鐘先 fetch；寫 `data/*.json`（場地、avail、changes、
  grab、sessions、notif-state、venue-attrs、meta 等）同一個 commit 雙寫去
  `main` 同 orphan `data` branch；之後 dispatch Pages deploy workflow。
- `data/meta.json`（worker 寫）：`generated_utc`、`generated_hk`、`source`、
  `datasets`、`total_records`、`activity_refreshed`、`mirror` 版本標記。
- 路由：`GET /health` → 200；`GET /` → 200（列 endpoints）；`GET /run?key=` 手動
  觸發 mirror（202）；`/tg-test` 連線測試。舊文件講嘅根路徑 404 已修好。
- Secret 只用 `env.GITHUB_PAT`／`RUN_KEY`／`TG_BOT_TOKEN` 等環境變數，冇 hard-code。
- 雙寫 cutover（停寫 `main`）**未做**：代碼仍然雙寫，Web 已改讀 `data` branch。
  背景同 rollback 見 `docs/DATA_SPLIT.md`（該文件係過渡期記錄，部分現況以本文件為準）。

### 3.4 `poller/` — Python poller（Server 端）

- Module：`main`、`cycle`、`fetch`、`parse`、`diff`、`gate`、`seq`、`notify`、
  `db`、`config`、`schema.sql`。`CYCLE_SECONDS = 60`、`STAGGER_SECONDS = 8`、
  `ACTIVITY_EVERY_SECONDS = 900`。
- Pipeline：fetch → diff 分類（new／inc／dec／gone，unchanged 無 event 防重複）→
  gate latch 退避（90/150/240/300 秒上限）→ seq block 分配（counter 永不倒退）→
  單一 SQLite transaction 持久化 → notify 過濾（只有 new/inc 先通知）。
- State：SQLite（`DB_PATH`，預設 `/opt/smartplay/state.db`）；WAF cookie 持久化
  （`COOKIES_PATH`，預設 `/opt/smartplay/cookies.json`）。
- 通知：Telegram（`TG_TOKEN`／`TG_CHAT`／`TG_THREAD`），可選 ntfy／R2。
- 運行：systemd，見 §3.6。形式模型見 §3.7。

### 3.5 `fetch_data.py` — 獨立 mirror 腳本

- 拉齊 6 個 dataset（5 場地＋`activity-prog`），compact 後寫 `data/*.json`。
  冇 workflow 直接引用佢，定位係手動／後備 mirror，唔係生產主線（主線係 worker）。
- 容錯：120 秒 HTTP timeout、每 dataset 3 次嘗試（間隔 5 秒）、gzip 按
  `Content-Encoding` 解壓、payload 必須係 JSON list 先接受、逐 dataset 失敗隔離
  （失敗保留舊完整檔，唔影響其他 dataset）。
- 寫入原子化：同目錄 temp file + fsync + `os.replace`，中斷唔會留截斷檔。
- `data/meta.json`（本腳本寫）：`generated_utc`、`generated_hk`、`source`、
  `datasets`、`total_records`、`dataset_records`（逐 dataset 記錄數）、
  `succeeded_datasets`、`failed_datasets`、`success_count`、`failure_count`。
  同 worker 寫嘅 meta 形狀大致對齊，欄位以各自代碼為準。
- 單元測試：`tests/test_fetch_data.py`（原子寫入、gzip／plain 解碼、payload
  拒絕、meta 統計、失敗隔離、retry 後成功），唔打 live network。

### 3.6 `ops/` — systemd units

- `smartplay-poller.service`：`User=ubuntu`、`WorkingDirectory=/opt/smartplay`、
  `EnvironmentFile=/opt/smartplay/.env`（必填，secret 只放嗰度）、
  `ExecStart=/opt/smartplay/venv/bin/python -m poller.main`，同 `poller/config.py`
  預設路徑一致。`Restart=always`＋指數退避（`RestartSteps=5`、
  `RestartMaxDelaySec=300`）＋ start limit（5 次／300 秒），crash loop 會退避後
  停低並經 `OnFailure` 觸發 alert。`MemoryMax=1G`、`CPUQuota=150%`、
  `TimeoutStopSec=120`、`NoNewPrivileges`、`PrivateTmp`。
- `smartplay-alert@.service`：oneshot 失敗通知，`TimeoutStartSec=30`，
  curl `--max-time 10`，token 由環境檔讀，缺 token 只 log 唔失敗。
- 操作程序見 `docs/RUNBOOK.md`。

### 3.7 `docs/formal/` — 形式驗證模型

- `docs/formal/PlayFinder.lean`：Lean 4 規格，兩層 invariants——Android app
  （grant expiry、push activity、watchlist cap、availability rendering）同
  server poller pipeline（diff 分類、notify 真值表、gate latch ladder 上限、
  seq block 不重疊、cycle 狀態機），2026-12-11 同 poller 代碼同步（PR #60）。
- CI 冇 pin Lean toolchain，呢份係 written specification，唔係 machine-checked
  proof；文件頭有註明。

### 3.8 CI workflows（`.github/workflows/`）

| Workflow | 用途 |
|---|---|
| `guardrails.yml` | Guardrails & Tests：PR 同 main push 跑 `check_guardrails.py` + pytest |
| `update-data.yml` | Deploy Pages（`web/**`、`data/**` push 觸發） |
| `android-apk.yml` | Android unit tests、debug APK、R8 smoke、signed release |
| `android-apk-release.yml` | 發布 debug APK 去 stable Release tag |
| `worker-deploy.yml` | Wrangler deploy worker + `/health` smoke check |
| `cf-probe.yml` | Cloudflare token scope probe |

## 4. Data flow（現況）

| # | 流向 | 內容 | 頻率 |
|---|---|---|---|
| 1 | LCSD API → `worker/` | 6 dataset（活動每 15 分鐘） | cron 每分鐘，commit lock 150s |
| 2 | `worker/` → repo | commit `data/*.json` 雙寫 `main` + `data` branch | 每 ~2 分鐘一個 mirror commit |
| 3 | `data` branch → `web/` | Web 讀 raw URL feed（含 `changes.json`） | 用戶載入時 |
| 4 | `data` branch → `android/` | App 讀 feed，Room cache + WorkManager 輪詢 | App 內輪詢 |
| 5 | LCSD API → `poller/` | diff／gate／seq 後 Telegram 通知 | 每 60s 一 cycle |
| 6 | `fetch_data.py` → `data/` | 手動／後備 mirror，原子寫入 | 人手執行 |

## 5. URL 表

| 用途 | URL | 狀態 |
|---|---|---|
| Web（Pages） | `https://hkteddychan.github.io/PlayFinder/` | 生產 |
| Worker mirror | `https://smartplay-live-mirror.teddy-spot.workers.dev/health` | 生產，`/` 同 `/health` 都回 200 |
| Data feed | `https://raw.githubusercontent.com/hkteddychan/PlayFinder/data/data/<file>.json` | Web／Android 讀取端 |
| LCSD 開放數據 | `https://data.smartplay.lcsd.gov.hk/rest/cms/api/v1/publ/contents/open-data` | 上游 |
| Monorepo | `https://github.com/hkteddychan/PlayFinder` | public |

舊 `play-finder`（細階連字號）URL 同舊 worker 404 問題已成歷史，唔再係現況；
背景見 `docs/AUDIT.md` §7。

## 6. Secret 變數名表（只寫名，唔寫 value）

Secret 只放 Infisical／GitHub Actions secret／Wrangler secret／server 環境檔。
Repo、issue、PR、chat 入面只准出現變數名。

| 變數名 | 用途 | 邊度用 |
|---|---|---|
| `GITHUB_PAT` | Worker 寫 repo＋dispatch Pages workflow | `worker/`（Wrangler secret） |
| `RUN_KEY` | Worker `/run` 等路由鑑權 | `worker/`（Wrangler secret） |
| `TG_BOT_TOKEN` | Worker 發 Telegram | `worker/`（Wrangler secret） |
| `TG_TOKEN`／`TG_CHAT`／`TG_THREAD` | Poller Telegram 通知 | `poller/`（`/opt/smartplay/.env`） |
| `NTFY_URL`、`R2_*` | 可選 ntfy／R2 | `poller/` |
| `DB_PATH`／`COOKIES_PATH` | Poller state 路徑（唔係 secret） | `poller/` |
| `CLOUDFLARE_API_TOKEN` | Worker deploy | GitHub Actions secret |
| `KEYSTORE_B64`／`KEYSTORE_PASS`／`KEY_ALIAS`／`KEY_PASS` | Android release signing | GitHub Actions secret |

## 7. 未核實／待決事項

- 雙寫 cutover（worker 停寫 `main`）未做，代碼仍然雙寫；幾時 cutover 未定。
- `esp32/` firmware 而家唔喺 repo，佢嘅現況同 OTA 路徑未由本 repo 核實。
- 舊 vault repo 是否已 archive，未由本 repo 核實。
- Lean 模型未 machine-check（CI 無 Lean toolchain）。
- git history 入面舊 data commit 唔會 rewrite（要另批先做 `filter-repo`）。
