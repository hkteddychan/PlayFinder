"""PR 品質守門員：hkteddychan/PlayFinder。

兩項檢查（全部本地執行，唔使上網）：
  1. 體積預算 — web/index.html gzip（level 9）唔可以超過上限；
     2026-12-11 首頁深藍 redesign 後量度 24,420 bytes，上限調整為 25,600 bytes。
     有人合理加大，要有意識咁改 MAX_GZIP_BYTES 並喺 PR 講明。
  2. 禁臨時補丁註解 — poller/、worker/、web/、android/app/src/main/
     下面嘅 .py／.js／.kt／.html 唔可以出現 TODO／FIXME／HACK／XXX。

用法：
    python3 verification/check_guardrails.py

每項檢查輸出一行證據：
    <檢查> | <YYYY-MM-DD HH:MM HKT> | PASS — <詳情>
全部通過 exit 0；任何一項 FAIL exit 1。
只用 Python 標準庫；唔需要安裝任何嘢。
"""

from __future__ import annotations

import gzip
import re
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

INDEX_HTML = ROOT / "web" / "index.html"
MAX_GZIP_BYTES = 25_600  # 2026-12-11 redesign 實測 24,420 bytes + 約 1.2 KB headroom
GZIP_LEVEL = 9

SCAN_DIRS = ("poller", "worker", "web", "android/app/src/main")
SCAN_EXTENSIONS = (".py", ".js", ".kt", ".html")
BANNED_PATTERN = re.compile(r"\b(?:TODO|FIXME|HACK|XXX)\b")

HKT = timezone(timedelta(hours=8))


def now_hkt() -> str:
    return datetime.now(HKT).strftime("%Y-%m-%d %H:%M HKT")


def _kb(nbytes: int) -> str:
    return f"{nbytes / 1024:.2f} KB"


def check_size_budget() -> tuple[bool, str]:
    try:
        raw = INDEX_HTML.read_bytes()
    except OSError as exc:
        return False, f"size budget | {now_hkt()} | FAIL — 讀唔到 web/index.html：{exc}"
    actual = len(gzip.compress(raw, compresslevel=GZIP_LEVEL))
    detail = (
        f"web/index.html gzip {actual} bytes（{_kb(actual)}），"
        f"上限 {MAX_GZIP_BYTES} bytes（{_kb(MAX_GZIP_BYTES)}）"
    )
    if actual > MAX_GZIP_BYTES:
        return False, f"size budget | {now_hkt()} | FAIL — {detail}"
    return True, f"size budget | {now_hkt()} | PASS — {detail}"


def check_banned_annotations() -> tuple[bool, str]:
    hits: list[str] = []
    for dirname in SCAN_DIRS:
        base = ROOT / dirname
        if not base.is_dir():
            return False, f"banned annotations | {now_hkt()} | FAIL — 搵唔到目錄 {dirname}/"
        for path in sorted(base.rglob("*")):
            if not path.is_file() or path.suffix not in SCAN_EXTENSIONS:
                continue
            try:
                text = path.read_text(encoding="utf-8", errors="replace")
            except OSError as exc:
                return False, (
                    f"banned annotations | {now_hkt()} | "
                    f"FAIL — 讀唔到 {path.relative_to(ROOT)}：{exc}"
                )
            for lineno, line in enumerate(text.splitlines(), start=1):
                match = BANNED_PATTERN.search(line)
                if match:
                    hits.append(
                        f"{path.relative_to(ROOT)}:{lineno}: "
                        f"{match.group(0)} — {line.strip()[:100]}"
                    )
    if hits:
        lines = "\n".join(f"  {hit}" for hit in hits)
        return False, (
            f"banned annotations | {now_hkt()} | "
            f"FAIL — {len(hits)} 處禁用的臨時註解：\n{lines}"
        )
    return True, (
        f"banned annotations | {now_hkt()} | PASS — "
        f"{'、'.join(SCAN_DIRS)} 無 TODO／FIXME／HACK／XXX"
    )


def main() -> int:
    results = []
    for check in (check_size_budget, check_banned_annotations):
        ok, line = check()
        print(line)
        results.append(ok)
    if all(results):
        print("guardrails 全部通過（體積預算／禁臨時註解）")
        return 0
    print(f"{results.count(False)} check(s) failed")
    return 1


if __name__ == "__main__":
    sys.exit(main())
