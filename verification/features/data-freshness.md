# 數據新鮮（Data freshness）

頁頂「更新於」時間＋新數據橫幅：用戶判斷數據新唔新鮮嘅唯一途徑。
由 `data/meta.json` 嘅 `generated_utc`／`generated_hk` 驅動。

## Sub-features

- `freshness-header-time` — 頁頂「更新於 <時間>」（`meta.generated_utc` 轉 HKT 顯示）
- `freshness-new-data-banner` — 背景 poll `data/meta.json`，有新版本就出更新橫幅
  （`myMetaUtc` 對新 `generated_utc`；撳 dismiss 後同一版本唔再煩）
- `freshness-driver-check` — driver 嘅數據新鮮檢查（Pages meta 對 `data` branch mirror commit）

## How to get to it (user POV)

- 開 `https://hkteddychan.github.io/smartplay-live/`，頁頂就見到「更新於 …」。
- 頁面開住唔閂，mirror 出新數據嗰陣會彈更新橫幅。

## Driving it with `verification/smartplay_live.py`

Preconditions:

- Baseline：跑 `python verification/smartplay_live.py`，三項齊 PASS（呢個 feature 本身就係第三項）。

Steps:

- HTTP 證明：`curl -s https://hkteddychan.github.io/smartplay-live/data/meta.json`
  應回 JSON，含 `generated_utc`／`generated_hk`／`datasets`／`total_records`。
- 對照頁頂：頁頂「更新於」時間應等於 `generated_utc` 轉做 HKT 嘅時間
  （例如 `generated_hk` 係 `2026-12-10 01:25`，頁頂就應顯示相應時間）。
- 跑 driver：`GITHUB_TOKEN=<token> python verification/smartplay_live.py`——
  第三行應 PASS，寫明 generated 時間（距今幾分鐘）＋mirror commit sha7＋相差幾分鐘。
  兩者相差 ≤ 30 分鐘而且生成時間距今 ≤ 30 分鐘先算 PASS。
- 新數據橫幅（手動）：頁面開住，等下一輪 mirror（約每 2 分鐘）→ 應彈更新橫幅；
  撳 dismiss → 同一版本唔再彈。

## Gotchas

- 新鮮度有兩個時間，唔好撈埋：`generated_utc`（數據生成時間）vs mirror commit 時間
  （寫入 `data` branch 嘅時間）vs Pages deploy 時間（deploy 有 retry／cooldown，
  可能落後 mirror 幾分鐘）。driver 比較嘅係頭兩個；如果 Pages deploy 落後太多，
  Pages meta 會舊，driver 會 FAIL——嗰個係真問題，唔好放寬 30 分鐘限額。
- `meta.json` 入面 `activity_refreshed: false` 唔代表數據舊——佢只係話呢輪活動數據無刷新；
  新鮮度只睇 `generated_utc`。
- 未認證 GitHub API 每小時得 60 次；撞限額嗰陣 driver 會明確 FAIL（403），唔會當 PASS——
  用 `GITHUB_TOKEN` 再跑，唔好改 code 去 skip 呢項。
