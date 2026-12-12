"""對外文案品牌合規 guardrail 測試。

禁用字眼唔可以出現喺用戶可見文案（Web 可見文字／Meta／JS 字串、
Android strings.xml、UI／通知 Kotlin 字串常數）；實際網址、註解同
程式碼識別字唔受影響。
"""

import importlib.util
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parent.parent
_SPEC = importlib.util.spec_from_file_location(
    "check_guardrails", ROOT / "verification" / "check_guardrails.py"
)
guardrails = importlib.util.module_from_spec(_SPEC)
_SPEC.loader.exec_module(guardrails)

BANNED_TERMS = ["SmartPLAY", "smartplay", "官方", "康文署", "LCSD", "lcsd"]


@pytest.mark.parametrize("term", BANNED_TERMS)
def test_find_banned_public_terms_catches_each_term(term):
    assert guardrails.find_banned_public_terms(f"前往{term}預訂") == [term]


@pytest.mark.parametrize("term", BANNED_TERMS)
def test_html_visible_text_catches_each_term(term):
    html = f"<html><body><h1>前往{term}預訂</h1></body></html>"
    texts = guardrails.extract_html_public_texts(html)
    assert any(guardrails.find_banned_public_terms(t) for t in texts)


@pytest.mark.parametrize("term", BANNED_TERMS)
def test_html_meta_and_attributes_catch_each_term(term):
    html = (
        f'<html><head><meta name="description" content="{term}場地"></head>'
        f'<body><input placeholder="搜尋{term}"></body></html>'
    )
    texts = guardrails.extract_html_public_texts(html)
    hits = [t for t in texts if guardrails.find_banned_public_terms(t)]
    assert len(hits) == 2


@pytest.mark.parametrize("term", BANNED_TERMS)
def test_html_script_string_catches_each_term(term):
    html = f"<html><body><script>const label = '{term}預訂';</script></body></html>"
    texts = guardrails.extract_html_public_texts(html)
    assert any(guardrails.find_banned_public_terms(t) for t in texts)


@pytest.mark.parametrize("term", BANNED_TERMS)
def test_strings_xml_catches_each_term(term):
    xml = f'<resources><string name="x">前往{term}預訂</string></resources>'
    values = guardrails.extract_strings_xml_values(xml)
    assert guardrails.find_banned_public_terms(values[0]) == [term]


@pytest.mark.parametrize("term", BANNED_TERMS)
def test_kotlin_string_literal_catches_each_term(term):
    source = f'val label = "前往{term}預訂"'
    literals = guardrails.extract_kotlin_string_literals(source)
    assert guardrails.find_banned_public_terms(literals[0]) == [term]


def test_urls_containing_banned_terms_are_ignored():
    text = "前往預訂 https://www.smartplay.lcsd.gov.hk/home 完成"
    assert guardrails.find_banned_public_terms(text) == []
    html = '<a href="https://www.smartplay.lcsd.gov.hk/home">前往預訂</a>'
    texts = guardrails.extract_html_public_texts(html)
    assert not any(guardrails.find_banned_public_terms(t) for t in texts)
    kotlin = 'const val BOOKING_URL = "https://www.lcsd.gov.hk/smartplay"'
    literals = guardrails.extract_kotlin_string_literals(kotlin)
    assert not any(guardrails.find_banned_public_terms(t) for t in literals)


def test_kotlin_comments_and_identifiers_are_ignored():
    source = (
        "// 官方 SmartPLAY LCSD 康文署\n"
        "val lcsdField = smartplayUrl\n"
        'val label = "場地預訂頁面"\n'
    )
    literals = guardrails.extract_kotlin_string_literals(source)
    assert literals == ["場地預訂頁面"]
    assert not any(guardrails.find_banned_public_terms(t) for t in literals)


def test_cleaned_tree_passes_public_copy_check():
    ok, line = guardrails.check_public_copy()
    assert ok, line
    assert guardrails.public_copy_hits() == []
