# 放場記錄（Grab records）

記錄放場（grab）歷史：由 `data/sessions.json` 驅動（另有 `data/grab.json`／`data/grab-state.json`）。

## Sub-features

- `grab-records-list` — 列出放場記錄（`fetchFeed('data/sessions.json')`）
- `grab-records-filter-district` — 地區篩選（記錄話 district filter 先準，要 ST 齊咗先重繪）

## How to get to it (user POV)

- 開 `https://hkteddychan.github.io/smartplay-live/`，撳 tab「📜 放場記錄」
  （`aria-controls="panel-session"`）。

## Driving it with `verification/smartplay_live.py` + browser

Preconditions:

- Baseline：跑 `python verification/smartplay_live.py`，三項齊 PASS。
- Browser 開 Pages，撳入「📜 放場記錄」tab。

Steps:

- HTTP 證明：`curl -s https://hkteddychan.github.io/smartplay-live/data/sessions.json | head -c 200`
  應回 JSON。
- 撳入 tab → 應見到放場記錄列表；揀地區篩選 → 列表只顯示該地區嘅記錄。

## Gotchas

- 原始碼註解話 district filter 要等 ST 齊咗先重繪先準；如果地區篩選結果唔啱，
  先確認數據本身齊唔齊，唔好即刻當 UI bug。
- 呢個 tab 顯示嘅係歷史記錄，唔係即時餘額——唔好用佢嚟驗證數據新鮮；
  數據新鮮用 `data-freshness.md` 嗰個 recipe。
