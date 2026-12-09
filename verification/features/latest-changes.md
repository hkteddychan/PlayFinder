# 最新改變（Latest changes）

最近嘅數據改變（新增／減少嘅餘額）：由 `data/changes.json` 驅動。

## Sub-features

- `latest-changes-list` — 列出最新改變（`fetchFeed('data/changes.json')`）

## How to get to it (user POV)

- 開 `https://hkteddychan.github.io/smartplay-live/`，撳 tab「🔔 最新改變」
  （`aria-controls="panel-changes"`）。

## Driving it with `verification/smartplay_live.py` + browser

Preconditions:

- Baseline：跑 `python verification/smartplay_live.py`，三項齊 PASS。
- Browser 開 Pages，撳入「🔔 最新改變」tab。

Steps:

- HTTP 證明：`curl -s https://hkteddychan.github.io/smartplay-live/data/changes.json`
  應回 JSON（通常好細，得幾百 bytes）。
- 撳入 tab → 應見到最近改變列表；如果呢輪無改變，應見到明確嘅空狀態，唔係錯誤。

## Gotchas

- `changes.json` 好細（約 288 bytes），如果佢係空／得好少內容，唔代表壞咗——
  可能呢輪真係無改變。對照 `data/meta.json` 嘅 `generated_utc` 確認數據本身有更新。
