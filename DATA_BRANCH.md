# `data` branch — SmartPLAY Live 數據 feed（orphan）

呢個係 **orphan branch**，只放數據 feed JSON，唔放代碼。目的：令 `main` 唔再每分鐘因為
數據 commit 而肥大；代碼 PR 照常喺 `main`。

## 內容

| 路徑 | 內容 | 產生者 |
|---|---|---|
| `data/*.json` | 康文署原始 open-data（badminton / basketball / volleyball / tennis / turf-soccer-pitch / activity-prog）＋ `meta.json` | worker mirror（LCSD API） |
| `esp32/*.json` | 網站／ESP32 用嘅精簡 feed（browse / changes / changes-eve / sessions / avail / notif-state / status / status-history / grab / hist 等） | worker mirror（buildEspFeeds） |
| `esp32/hist/`、`esp32/hist-grab/` | 永久放場歷史（月度聚合） | worker mirror |

## 讀取（過渡期雙寫 ≥ 7 日）

- 舊：`https://hkteddychan.github.io/smartplay-live/...`（Pages，由 `main` deploy）
- 新：`https://raw.githubusercontent.com/hkteddychan/smartplay-live/data/...`

過渡期 worker 會**雙寫** `main` + `data`；讀取端可先雙讀（先試 data，404 再回落 main），
對比一致先 cutover。cutover = 停 main 寫入（見 #140 之五）。

## 鐵律

- 只用 PR／worker 寫入，唔人手 force-push。
- 唔放 secret value；只寫變數名。
- 呢個 branch 冇 `main` 嘅 history（orphan），刪咗唔影響代碼。
