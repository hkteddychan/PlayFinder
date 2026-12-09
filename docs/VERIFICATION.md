# VERIFICATION — smartplay-live（Play Finder）verification skill

> poteto 式 verification skill：drive 真 app（live Pages＋真 worker＋真 mirror
> commit），唔係淨係驗 CI。來源：pstack 學習筆記 §7 P1；採納 PR #48 嘅形狀，
> 補返 #48 REVIEW FAIL 嗰四項，再加 `verification/features/` feature map。
> 關聯：Issue #44（parent skill，PR #48 Draft 未 merge）／Issue #49（本 skill）。
> 如果 #48 先 merge，呢個 skill 以 #49 嘅 PR 為準 rebase。

## Skill 位置

- 程式：`verification/smartplay_live.py`（driver：launch／doctor／drive／evidence／cleanup）
- 文件：本檔 `docs/VERIFICATION.md`
- Feature map：`verification/features/`（`README.md`＋每個 user-facing feature 一檔）

## Launch

無本地 server 要起。個「app」係已經 deploy 咗嘅 live 系統：

- Pages：https://hkteddychan.github.io/smartplay-live/
- Worker：https://smartplay-live-mirror.teddy-spot.workers.dev/health
- 數據：Pages 嘅 `data/meta.json`（用戶見到嘅數據）＋ `data` branch 最新 mirror commit

Ready＝三個 live 端點都答到，唔係淨係 process 起緊。

```bash
python verification/smartplay_live.py
GITHUB_TOKEN=<token> python verification/smartplay_live.py  # 避開未認證 API 限額
```

只用 Python 標準庫；唔需要安裝任何嘢。`GITHUB_TOKEN` 唔係 secret 寫入 repo——
用你自己嘅 token（未認證每小時 60 次，mirror 檢查好易撞限額；撞到會明確 FAIL，
唔會靜靜地當 PASS）。

## Doctor（read-only，drive 之前先跑）

```bash
curl -s -o /dev/null -w '%{http_code}\n' https://hkteddychan.github.io/smartplay-live/
curl -s https://smartplay-live-mirror.teddy-spot.workers.dev/health
curl -s https://hkteddychan.github.io/smartplay-live/data/meta.json
```

三個之中任何一個唔係 200／唔係預期內容，先唔好 drive：修好 live 系統先，
唔好放寬個 check 去令佢 pass。

## Drive

跑 driver（一次過三項齊）：

```bash
python verification/smartplay_live.py
```

再揀 feature map 入面一個 feature，用 browser 照 `Driving it with …` 嗰節行一次
（例如撳「設施餘額」tab、揀運動＋地區，見到餘額表）。UI drive 要 browser；
driver 本身覆蓋 HTTP 表面（Pages／worker／數據新鮮）。

## Evidence（證據格式，硬性規定）

每項檢查輸出一行證據：

```
<url> | <YYYY-MM-DD HH:MM HKT> | PASS — <詳情>
```

每次 run 嘅證據行要寫入兩個地方：

1. **PR 內文第三行**（第一行 `Closes #N`，第二行改咗咩，第三行 Evidence：live URL＋時間＋結果）。
2. **DONE_VERIFIED comment**（同 PR 內文第三行一樣嘅證據行＋live run 輸出）。

**Cron／定期執行規則：任何 cron／定期執行嘅聲稱都要有 run 連結，唔准淨係寫字。**
本 skill 目前無任何 cron 宣稱（#48 原本「每日 30 分鐘 Cron／Telegram Debug 72608」
無證據，已經刪走）。如果之後有人加 cron 宣稱，必須附 run 連結先准寫入本檔。

## 交貨前 live run（實跑輸出，2026-12-10 01:26 HKT）

```text
$ GITHUB_TOKEN=<token> python verification/smartplay_live.py
https://hkteddychan.github.io/smartplay-live/ | 2026-12-10 01:26 HKT | PASS — HTTP 200
https://smartplay-live-mirror.teddy-spot.workers.dev/health | 2026-12-10 01:26 HKT | PASS — HTTP 200, ok=true
https://hkteddychan.github.io/smartplay-live/data/meta.json | 2026-12-10 01:26 HKT | PASS — generated 2026-12-10 01:25 HKT （1 分鐘前）；mirror commit 2294f1f @2026-12-10 01:26 HKT，相差 0 分鐘

smartplay-live live 驗證全部通過（Pages 200／worker /health 200／數據新鮮）
exit 0
```

負面測試（同一日 01:27 HKT，證明個 check 識 fail，唔係永遠 PASS）：
不存在嘅 Pages 路徑回 404 → FAIL；不存在嘅 worker 路徑回 404 → FAIL。

## Cleanup

本 skill 唔開任何本地 instance、唔寫任何 scratch state，所以無嘢要清。
證據（上面嘅 run 輸出）唔可以因為 cleanup 而消失——一個食咗證明嘅 cleanup 就係 fail。
