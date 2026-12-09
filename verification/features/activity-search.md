# 活動搜尋（Activity search）

搵康文署活動（唔係場地餘額）：由 `data/activity-prog.json` 驅動。

## Sub-features

- `activity-search` — 搜尋活動（`fetchFeed('data/activity-prog.json')`）
- `activity-list` — 列出符合嘅活動

## How to get to it (user POV)

- 開 `https://hkteddychan.github.io/smartplay-live/`，撳 tab「🏊 活動搜尋」
 （`aria-controls="panel-activity"`）。

## Driving it with `verification/smartplay_live.py` + browser

Preconditions:

- Baseline：跑 `python verification/smartplay_live.py`，三項齊 PASS。
- Browser 開 Pages，撳入「🏊 活動搜尋」tab。

Steps:

- HTTP 證明：`curl -s https://hkteddychan.github.io/smartplay-live/data/activity-prog.json | head -c 200`
  應回 JSON（活動數據檔存在）。
- 喺 tab 入面做一次搜尋 → 應見到活動列表；搜一個肯定無結果嘅字 → 應見到明確嘅
  「無 match」空狀態，唔係空白／載入中 hang 住。

## Gotchas

- 呢個 tab 嘅數據檔係 `activity-prog.json`（11 MB 級大檔），唔係 `data/<sport>.json`；
  首次載入可能較慢，唔好當佢 hang 咗——等 network 完成先判斷。
- 「無 match」同「search 唔用得」係兩回事：前者係空狀態，後者係錯誤／hang 住；
  驗證嗰陣要分清楚。
