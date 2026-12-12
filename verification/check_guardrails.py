"""PR 品質守門員：hkteddychan/PlayFinder。

三項檢查（全部本地執行，唔使上網）：
  1. 體積預算 — web/index.html gzip（level 9）唔可以超過上限；
     2026-12-11 首頁深藍 redesign 後量度 24,420 bytes，上限調整為 25,600 bytes。
     有人合理加大，要有意識咁改 MAX_GZIP_BYTES 並喺 PR 講明。
  2. 禁臨時補丁註解 — poller/、worker/、web/、android/app/src/main/
     下面嘅 .py／.js／.kt／.html 唔可以出現 TODO／FIXME／HACK／XXX。
  3. 對外文案品牌合規 — Web 可見文字／Meta／JS 字串、Android
     strings.xml 同 UI／通知 Kotlin 字串常數，唔可以出現禁用品牌字眼
     （實際 http/https 網址內部除外；程式碼識別字同註解唔掃）。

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
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone
from html.parser import HTMLParser
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

INDEX_HTML = ROOT / "web" / "index.html"
MAX_GZIP_BYTES = 25_600  # 2026-12-11 redesign 實測 24,420 bytes + 約 1.2 KB headroom
GZIP_LEVEL = 9

SCAN_DIRS = ("poller", "worker", "web", "android/app/src/main")
SCAN_EXTENSIONS = (".py", ".js", ".kt", ".html")
BANNED_PATTERN = re.compile(r"\b(?:TODO|FIXME|HACK|XXX)\b")

# 對外文案禁用字眼（品牌合規）：只掃用戶可見文字，唔掃識別字／註解／網址。
BANNED_PUBLIC_PATTERN = re.compile(r"smartplay|lcsd|官方|康文署", re.IGNORECASE)
URL_PATTERN = re.compile(r"https?://[^\s\"'<>)\]}]+", re.IGNORECASE)
PUBLIC_HTML_FILES = ("web/index.html", "web/privacy/index.html")
PUBLIC_STRINGS_XML = "android/app/src/main/res/values/strings.xml"
PUBLIC_KOTLIN_DIR = "android/app/src/main/java/com/playfinder/app/ui"
PUBLIC_KOTLIN_EXTRA = (
    "android/app/src/main/java/com/playfinder/app/alerts/AlertNotifier.kt",
)
_VISIBLE_ATTRS = ("placeholder", "aria-label", "alt", "title")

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


def strip_urls(text: str) -> str:
    """移除實際 http/https 網址，入面嘅字眼唔算對外文案。"""
    return URL_PATTERN.sub("", text)


def find_banned_public_terms(text: str) -> list[str]:
    """回傳一段對外文字入面命中嘅禁用字眼（網址內部除外）。"""
    return [m.group(0) for m in BANNED_PUBLIC_PATTERN.finditer(strip_urls(text))]


def extract_quoted_strings(source: str, *, triple_quotes: bool = False) -> list[str]:
    """抽出 JS／Kotlin 字串常數，跳過 // 同 /* */ 註解。

    只認字串字面值，所以識別字（例如 lcsd 欄位名變數）唔會誤報。
    """
    strings: list[str] = []
    i, n = 0, len(source)
    while i < n:
        if source.startswith("//", i):
            newline = source.find("\n", i)
            i = n if newline == -1 else newline + 1
        elif source.startswith("/*", i):
            end = source.find("*/", i + 2)
            i = n if end == -1 else end + 2
        elif triple_quotes and source.startswith('"""', i):
            end = source.find('"""', i + 3)
            if end == -1:
                strings.append(source[i + 3:])
                break
            strings.append(source[i + 3:end])
            i = end + 3
        elif source[i] in "'\"`":
            quote = source[i]
            i += 1
            buf: list[str] = []
            while i < n:
                ch = source[i]
                if ch == "\\" and i + 1 < n:
                    buf.append(source[i:i + 2])
                    i += 2
                elif ch == quote:
                    i += 1
                    break
                elif ch == "\n" and quote != "`":
                    break
                else:
                    buf.append(ch)
                    i += 1
            strings.append("".join(buf))
        else:
            i += 1
    return strings


class _PublicTextParser(HTMLParser):
    """收集 HTML 可見文字、Meta content、可見屬性同 JS 字串常數。"""

    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.texts: list[str] = []
        self._script_parts: list[str] = []
        self._mode: str | None = None

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        if tag in ("script", "style"):
            self._mode = tag
        attr_map = {name: value for name, value in attrs if value}
        if tag == "meta" and attr_map.get("content"):
            self.texts.append(attr_map["content"])
        for name in _VISIBLE_ATTRS:
            if attr_map.get(name):
                self.texts.append(attr_map[name])

    def handle_endtag(self, tag: str) -> None:
        if tag == self._mode:
            self._mode = None

    def handle_data(self, data: str) -> None:
        if self._mode == "script":
            self._script_parts.append(data)
        elif self._mode != "style" and data.strip():
            self.texts.append(data)

    def public_texts(self) -> list[str]:
        # JS 字串常數包含動態產生嘅卡片／分享／提示文案，一併檢查；
        # 純網址字串會喺 find_banned_public_terms 入面被剔走。
        script = "\n".join(self._script_parts)
        return self.texts + extract_quoted_strings(script)


def extract_html_public_texts(html: str) -> list[str]:
    parser = _PublicTextParser()
    parser.feed(html)
    parser.close()
    return parser.public_texts()


def extract_strings_xml_values(xml_text: str) -> list[str]:
    root = ET.fromstring(xml_text)
    return ["".join(elem.itertext()) for elem in root.iter("string")]


def extract_kotlin_string_literals(source: str) -> list[str]:
    return extract_quoted_strings(source, triple_quotes=True)


def _hits_in_texts(label: str, texts: list[str]) -> list[str]:
    hits = []
    for text in texts:
        for term in find_banned_public_terms(text):
            snippet = " ".join(strip_urls(text).split())[:100]
            hits.append(f"{label}: {term} — {snippet}")
    return hits


def public_copy_hits(root: Path = ROOT) -> list[str]:
    """掃描所有對外文案表面，回傳命中清單（空清單即合格）。"""
    hits: list[str] = []
    for rel in PUBLIC_HTML_FILES:
        html = (root / rel).read_text(encoding="utf-8", errors="replace")
        hits.extend(_hits_in_texts(rel, extract_html_public_texts(html)))
    strings_xml = (root / PUBLIC_STRINGS_XML).read_text(
        encoding="utf-8", errors="replace"
    )
    hits.extend(
        _hits_in_texts(PUBLIC_STRINGS_XML, extract_strings_xml_values(strings_xml))
    )
    kotlin_files = sorted((root / PUBLIC_KOTLIN_DIR).glob("*.kt"))
    kotlin_files += [root / rel for rel in PUBLIC_KOTLIN_EXTRA]
    for path in kotlin_files:
        source = path.read_text(encoding="utf-8", errors="replace")
        rel = str(path.relative_to(root))
        hits.extend(_hits_in_texts(rel, extract_kotlin_string_literals(source)))
    return hits


def check_public_copy(root: Path = ROOT) -> tuple[bool, str]:
    try:
        hits = public_copy_hits(root)
    except (OSError, ET.ParseError) as exc:
        return False, f"public copy | {now_hkt()} | FAIL — 讀唔到對外文案檔案：{exc}"
    if hits:
        lines = "\n".join(f"  {hit}" for hit in hits)
        return False, (
            f"public copy | {now_hkt()} | "
            f"FAIL — {len(hits)} 處對外文案禁用字眼：\n{lines}"
        )
    return True, (
        f"public copy | {now_hkt()} | PASS — "
        "web/index.html、web/privacy/index.html、strings.xml、"
        "Android UI／通知字串無禁用品牌字眼（網址除外）"
    )


def main() -> int:
    results = []
    for check in (check_size_budget, check_banned_annotations, check_public_copy):
        ok, line = check()
        print(line)
        results.append(ok)
    if all(results):
        print("guardrails 全部通過（體積預算／禁臨時註解／對外文案）")
        return 0
    print(f"{results.count(False)} check(s) failed")
    return 1


if __name__ == "__main__":
    sys.exit(main())
