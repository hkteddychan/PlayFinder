# 設施餘額（Facility feed）

預設 tab：康文署場地即時餘額。用戶入到 Pages 第一眼見到嘅就係呢版。

## Sub-features

- `facility-list` — 依運動列出設施餘額（羽毛球／籃球／排球／網球／草地足球場）
- `facility-filter-sport` — 運動類型 pills 篩選
- `facility-filter-district` — 地區多選（全部／清除）
- `facility-filter-keyword` — 關鍵字搜尋（場地名／地址）
- `facility-filter-date-period` — 日期 chips＋時段 pills（早／午／晚）
- `facility-refresh` — 「🔄 更新」掣重新拉數據
- `facility-export-csv` — 「⬇️ 保存 CSV」下載目前篩選結果

## How to get to it (user POV)

- 開 `https://hkteddychan.github.io/smartplay-live/`，預設就係呢個 tab
  （tab 掣「🏸 設施餘額」，`aria-controls="panel-facility"`）。
- 由其他 tab 撳返「🏸 設施餘額」掣返嚟。

## Driving it with `verification/smartplay_live.py` + browser

Preconditions:

- Baseline：跑 `python verification/smartplay_live.py`，三項齊 PASS。
- Browser 開 `https://hkteddychan.github.io/smartplay-live/`，見到「Play Finder — 康文署場地即時餘額」。

Steps:

- 預設載入：頁面載入後應見到餘額表（唔係空白／錯誤）。HTTP 證明：
  `curl -s https://hkteddychan.github.io/smartplay-live/data/badminton.json | head -c 200`
  應回 JSON（運動數據檔存在）。
- 運動篩選：撳一個運動 pill（例如羽毛球）→ 表只顯示該運動嘅設施。
- 地區篩選：撳「全部地區 ▾」→ 揀一個地區 → 表只顯示該地區；撳「清除」→ 回到全部。
- 關鍵字：喺 `#f-search` 打場地名／地址關鍵字 → 表即時篩到相關行。
- 日期＋時段：撳日期 chip＋「早／午／晚」其中一個 → 表更新做該時段餘額。
- 更新：撳「🔄 更新」→ 頁頂「更新於 …」時間刷新（對照 `data/meta.json` 嘅 `generated_hk`）。
- 匯出：撳「⬇️ 保存 CSV」→ 下載到一個 CSV 檔，內容同畫面篩選結果一致。

## Gotchas

- 數據係懶載入：`loadSportData(k)` 每次只拉一個運動嘅 `data/<sport>.json`；
  未撳過嘅運動未拉過，唔好假設全部數據一開始已經喺晒度。
- `fetchFeed()` 先試 `DATA_BASE`（而家係 `https://raw.githubusercontent.com/hkteddychan/play-finder/data/`，
  注意係 `play-finder` repo 名，唔係 `smartplay-live`），失敗先回落去 Pages 相對路徑
  `data/<sport>.json`；如果兩個來源版本唔同，畫面顯示嘅可能係回落嗰份。
- 頁頂「更新於」時間嚟自 `data/meta.json` 嘅 `generated_utc`，唔係撳「更新」嗰一刻嘅本地時間。
