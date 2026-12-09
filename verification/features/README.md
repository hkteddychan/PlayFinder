# Feature map — smartplay-live（Play Finder）

User-facing 功能地圖。每個檔案固定四個 H2，順序唔變：
`Sub-features`／`How to get to it (user POV)`／`Driving it with <harness>`／`Gotchas`。
Harness＝`verification/smartplay_live.py`（HTTP 表面）＋ browser（UI 操作）。

## Baseline preconditions

- Pages 起緊：`https://hkteddychan.github.io/smartplay-live/` 回 200。
- 數據新鮮：跑 `python verification/smartplay_live.py`，三項齊 PASS 先 drive。
- 每個 recipe 由 baseline state 開始（重新載入頁面，唔依賴上一個 recipe 嘅狀態）。

## Driving conventions

- UI 操作用 browser，照檔案入面寫嘅確實 tab／掣名撳，唔用座標。
- 每個 command 當 literal；預期結果係可觀察嘅嘢（畫面／回應／檔案），唔係感覺。
- 證明要捉動作＋結果狀態，唔係淨係最後一個畫面。

## Proof and skip reporting

- UI proof＝操作＋結果畫面描述（＋截圖如果有）。
- HTTP proof＝command＋status＋body 摘要＋exit code。
- 一個 entry point 去唔到，只可以喺寫明嘗試過嘅 command＋未滿足嘅 precondition
  之下先叫 `verified-unreachable`；唔准將一個 skip 咗嘅 entry point 報成經另一條路驗證咗。
- 數據來源：Pages 嘅 `data/*.json`（`data/meta.json` 係版本）；`fetchFeed()`
  會先試 `DATA_BASE`（而家指去 `play-finder` repo 嘅 raw URL，見各檔 Gotchas），
  失敗先回落去 Pages 相對路徑。

## Index

| File | Feature |
| --- | --- |
| `facility-feed.md` | 設施餘額（預設 tab：康文署場地即時餘額） |
| `activity-search.md` | 活動搜尋 |
| `grab-records.md` | 放場記錄 |
| `latest-changes.md` | 最新改變 |
| `apps-tab.md` | Apps（Android APK 下載） |
| `data-freshness.md` | 數據新鮮（頁頂更新時間＋新數據橫幅） |
