#!/usr/bin/env python3
"""Add one conceptual SVG illustration to every paragraph of the Bruce article.

These are explanatory schematics, not photographs or experimental evidence.
The generator is deterministic so the snapshot can be reproduced.
"""

from __future__ import annotations

import argparse
import html
import json
import math
import random
from pathlib import Path
from typing import Any

PALETTES = [
    ("#6ee7d8", "#1f6f78"),
    ("#8fb8ff", "#334d9e"),
    ("#ffd479", "#8a5b2a"),
    ("#f7a1c4", "#7a3560"),
    ("#b8a1ff", "#4b3b8f"),
    ("#8fe3a8", "#2f6b46"),
    ("#ffb08f", "#8a4630"),
]

ILLUSTRATIONS = [
    ("دنیای اختری چیست؟", "توری ذهنی", "جهان مادی · اندیشه · لایهٔ نزدیک", "mesh", 0),
    ("دنیای اختری چیست؟", "ذهن‌مادهٔ شکل‌پذیر", "شکل‌پذیری · آفرینش · حساسیت", "blobs", 0),
    ("دنیای اختری چیست؟", "فیلم عکاسی حساس", "لنز · نور · تصویر", "camera", 0),
    ("رؤیا: سالن نمایش ناخودآگاه", "سالن نمایش خواب", "ناخودآگاه · صحنه · حل مسئله", "theater", 0),
    ("صورت‌های فکری", "رد پای اشیا", "شیء · تصویر · لایهٔ پایین", "imprint", 0),
    ("صورت‌های فکری", "لایه‌های دورتر", "فاصله · رقت · ته‌نشین", "layers", 0),
    ("صورت‌های فکری", "خانهٔ ناآشنا", "تاریکی · آشنایی · نقشهٔ ذهنی", "house", 0),
    ("صورت‌های فکری", "رد دوطرفه", "شیء · صورت فکری · دوطرفه", "imprint", 1),
    ("صورت‌های فکری", "صورت‌های قدیمی", "جابه‌جایی · رد قدیمی · رشد تازه", "imprint", 2),
    ("صورت‌های فکری", "زمین و ساختمان", "ساختمان · پارک · پل", "house", 1),
    ("صورت‌های فکری", "توجه، سوخت تصویر", "توجه جمعی · شهرت · تقویت", "attention", 0),
    ("بینایی اختری و بینایی کروی", "دید ۲۲۰ درجه", "۲۲۰ درجه · بدن فیزیکی · محدودیت", "vision", 0),
    ("بینایی اختری و بینایی کروی", "کشیده‌شدن توجه", "عادت · جهت · دید", "vision", 1),
    ("بینایی اختری و بینایی کروی", "آگاهی بدون چشم", "نقطهٔ آگاهی · شناوری · بدون اندام", "point", 0),
    ("بینایی اختری و بینایی کروی", "بینایی کروی", "کروی · نزدیک · کارآمدی", "vision", 2),
    ("بینایی اختری و بینایی کروی", "چپ و راست وارونه", "پشت سر · چپ و راست · فریب", "mirror", 0),
    ("بینایی اختری و بینایی کروی", "جهت‌های شناور", "وارونگی · محاسبه · اصلاح", "mirror", 1),
    ("قدرت تصویرسازی ناخودآگاه", "ابررایانهٔ ناخودآگاه", "ناخودآگاه · ابررایانه · تصویرسازی", "machine", 0),
    ("قدرت تصویرسازی ناخودآگاه", "پنج عامل آلیس", "توجه · انتظار · ترس · خواب · خستگی", "factors", 0),
    ("قدرت تصویرسازی ناخودآگاه", "دستور پخت سردرگمی", "ترکیب · سردرگمی · تشدید", "factors", 1),
    ("اثر آلیس در سرزمین عجایب", "درِ جابه‌جا", "دیوار · در · جابه‌جایی", "doors", 0),
    ("اثر آلیس در سرزمین عجایب", "درهای تکراری", "دو در · انتخاب · سرزمین عجایب", "doors", 1),
    ("اثر آلیس در سرزمین عجایب", "سرزمین عجایب", "قانون‌مندی · باورپذیری · شک", "doors", 2),
    ("اثر آلیس در سرزمین عجایب", "گونه‌های وارونگی", "وارونگی · جابه‌جایی · تکرار", "doors", 3),
    ("اثر آلیس در سرزمین عجایب", "لنگر تمرکز", "تمرکز · کار · رها نکردن", "focus", 0),
    ("اثر آلیس در سرزمین عجایب", "خلاقیت مهارشده", "خلاقیت · ابزار · قدرت", "crystal", 0),
    ("دست‌های ذوب‌شونده", "دست ذوب‌شونده", "بدن فیزیکی · بدن ذهنی · ذوب", "hand", 0),
    ("دست‌های ذوب‌شونده", "نگاه آگاهانه", "نگاه · آفرینش · فروپاشی", "hand", 1),
    ("اشیای ساخته‌شده با صورت فکری", "ماندگاری آفریده", "تصویرسازی · زمان · تلاش", "crystal", 1),
    ("اشیای ساخته‌شده با صورت فکری", "فریب ناخودآگاه", "ناخودآگاه · فریب · ماندگاری", "machine", 1),
    ("خروج از بدن چگونه رخ می‌دهد؟", "شارژ بدن انرژی", "بدن اتریک · شارژ · گسترش", "body", 0),
    ("خروج از بدن چگونه رخ می‌دهد؟", "کنترل آگاهانه", "کنترل · آگاهی · تجربه", "body", 1),
    ("سه نوع تجربه", "OOBE زمان واقعی", "زمان واقعی · نزدیک · OOBE", "modes", 0),
    ("سه نوع تجربه", "آستانهٔ مرگ", "مرگ · ترس · بحران", "modes", 1),
    ("سه نوع تجربه", "چاکرا و مادهٔ اتریک", "چاکرا · مادهٔ اتریک · تمرین", "body", 2),
    ("سه نوع تجربه", "آزمون بیرونی", "آزمون · جاده · تصادف", "focus", 1),
    ("سه نوع تجربه", "زمان کشیده", "بُعد اختری · زمان · سیالیت", "modes", 2),
    ("سه نوع تجربه", "رؤیای شفاف", "خواب · آگاهی · کنترل", "modes", 3),
    ("سه نوع تجربه", "هوشیاری در اختری", "هوشیاری · اختری · پیوستار", "modes", 4),
    ("سه نوع تجربه", "سه تجربهٔ نزدیک", "جدایی · واقعیت · سه‌گانه", "modes", 5),
    ("جمع‌بندی: چارچوب بروس", "سه لایهٔ بروس", "مادی · حائل اتریک · اختری", "framework", 0),
    ("جمع‌بندی: چارچوب بروس", "توصیهٔ عملی", "تمرکز · دید روبه‌رو · پرهیز از پراکندگی", "focus", 2),
]


def polar(cx: float, cy: float, r: float, degrees: float) -> tuple[float, float]:
    radians = math.radians(degrees)
    return cx + r * math.cos(radians), cy + r * math.sin(radians)


def v_mesh(a: str, s: str, _: int) -> str:
    return f"""
    <circle cx="150" cy="70" r="55" fill="none" stroke="{a}" stroke-width="1.4"/>
    <ellipse cx="150" cy="70" rx="55" ry="21" fill="none" stroke="{a}" stroke-width="1" opacity=".8"/>
    <ellipse cx="150" cy="70" rx="21" ry="55" fill="none" stroke="{a}" stroke-width="1" opacity=".8"/>
    <path d="M95 70h110M108 42h84M108 98h84" stroke="{a}" stroke-width=".8" opacity=".7"/>
    <circle cx="150" cy="70" r="5" fill="{a}"/>
    <text x="150" y="142" text-anchor="middle" fill="#dbe7ff" font-size="11">جهان مادی</text>
    """


def v_blobs(a: str, s: str, _: int) -> str:
    return f"""
    <path d="M55 95C38 55 78 26 113 40c31 13 28 52 4 66-24 14-49 11-62-11Z" fill="{s}" fill-opacity=".24" stroke="{a}" stroke-width="1.3"/>
    <path d="M110 98c-16-32 17-58 48-47 28 10 30 43 10 58-20 15-48 11-58-11Z" fill="{a}" fill-opacity=".12" stroke="{a}" stroke-width="1.1"/>
    <path d="M78 58c13-16 37-18 50-4" fill="none" stroke="{a}" stroke-width="1.6" stroke-linecap="round"/>
    <circle cx="212" cy="42" r="3" fill="{a}"/><circle cx="226" cy="55" r="2" fill="{a}" opacity=".6"/>
    <text x="150" y="142" text-anchor="middle" fill="#dbe7ff" font-size="11">ذهن‌ماده</text>
    """


def v_camera(a: str, s: str, _: int) -> str:
    film = "".join(
        f'<rect x="{64 + i * 18}" y="116" width="10" height="12" rx="2" fill="{a}" opacity="{0.35 + i * 0.05}"/>'
        for i in range(8)
    )
    return f"""
    <rect x="55" y="32" width="145" height="72" rx="12" fill="{s}" fill-opacity=".25" stroke="{a}" stroke-width="1.4"/>
    <circle cx="128" cy="68" r="27" fill="none" stroke="{a}" stroke-width="2"/>
    <circle cx="128" cy="68" r="14" fill="{a}" fill-opacity=".18" stroke="{a}" stroke-width="1.2"/>
    <path d="M55 48h28" stroke="{a}" stroke-width="2" opacity=".5"/>
    {film}
    <text x="150" y="150" text-anchor="middle" fill="#dbe7ff" font-size="11">لنز و فیلم حساس</text>
    """


def v_theater(a: str, s: str, _: int) -> str:
    audience = "".join(
        f'<circle cx="{88 + i * 26}" cy="130" r="7" fill="{a}" opacity=".45"/>' for i in range(5)
    )
    return f"""
    <rect x="78" y="24" width="150" height="78" rx="8" fill="{s}" fill-opacity=".24" stroke="{a}" stroke-width="1.4"/>
    <path d="M40 132 78 102M40 132l38-16M40 132l38 4" stroke="{a}" stroke-width="1" opacity=".7"/>
    <path d="M40 132 228 60M40 132l188 20" stroke="{a}" stroke-width=".8" opacity=".35" stroke-dasharray="4 5"/>
    {audience}
    <text x="153" y="62" text-anchor="middle" fill="#dbe7ff" font-size="11">صحنهٔ ذهنی</text>
    """


def v_imprint(a: str, s: str, variant: int) -> str:
    offsets = [(0, 0, 1), (24, 8, .55), (48, 16, .28)][: 2 + variant]
    echoes = "".join(
        f'<rect x="{64 + dx}" y="{44 + dy}" width="52" height="52" rx="10" fill="none" stroke="{a}" stroke-width="1.2" opacity="{op}"/>'
        for dx, dy, op in offsets
    )
    return f"""
    {echoes}
    <rect x="64" y="44" width="52" height="52" rx="10" fill="{s}" fill-opacity=".25" stroke="{a}" stroke-width="1.5"/>
    <path d="M178 70h54" stroke="{a}" stroke-width="1.2" stroke-dasharray="5 5" opacity=".7"/>
    <path d="M226 65l9 5-9 5" fill="none" stroke="{a}" stroke-width="1.3"/>
    <text x="90" y="130" text-anchor="middle" fill="#dbe7ff" font-size="11">شیء</text>
    <text x="170" y="130" text-anchor="middle" fill="#dbe7ff" font-size="11" opacity=".75">رد</text>
    """


def v_layers(a: str, s: str, _: int) -> str:
    bands = "".join(
        f'<rect x="56" y="{22 + i * 28}" width="184" height="19" rx="9" fill="{a}" fill-opacity="{0.3 - i * 0.06}" stroke="{a}" stroke-width="1"/>'
        for i in range(4)
    )
    return f"""
    {bands}
    <path d="M252 30v100" stroke="{a}" stroke-width="1.2" stroke-dasharray="4 5" opacity=".6"/>
    <path d="M247 36l5-10 5 10M247 124l5 10 5-10" fill="none" stroke="{a}" stroke-width="1.2"/>
    <text x="148" y="36" text-anchor="middle" fill="#dbe7ff" font-size="10">نزدیک</text>
    <text x="148" y="120" text-anchor="middle" fill="#dbe7ff" font-size="10" opacity=".7">دور</text>
    """


def v_house(a: str, s: str, variant: int) -> str:
    if variant:
        return f"""
        <path d="M62 112V62l45-30 45 30v50" fill="{s}" fill-opacity=".24" stroke="{a}" stroke-width="1.4"/>
        <rect x="118" y="38" width="14" height="26" fill="{a}" fill-opacity=".25" stroke="{a}" stroke-width="1"/>
        <path d="M28 128c40-18 70-30 105-28 36 2 65 14 96 24" fill="none" stroke="{a}" stroke-width="1.4" stroke-dasharray="5 5"/>
        <path d="M172 84h42v34h-42z" fill="none" stroke="{a}" stroke-width="1.2" opacity=".75"/>
        <text x="150" y="146" text-anchor="middle" fill="#dbe7ff" font-size="11">پارک، خانه و پل</text>
        """
    return f"""
    <path d="M66 112V62l44-30 44 30v50" fill="{s}" fill-opacity=".24" stroke="{a}" stroke-width="1.4"/>
    <rect x="96" y="82" width="22" height="30" fill="{a}" fill-opacity=".2" stroke="{a}" stroke-width="1"/>
    <path d="M18 132c30-16 48-16 72-36 16-13 20-28 18-44" fill="none" stroke="{a}" stroke-width="1.3" stroke-dasharray="4 5"/>
    <circle cx="108" cy="52" r="3" fill="{a}"/>
    <text x="150" y="146" text-anchor="middle" fill="#dbe7ff" font-size="11">راهِ ناآشنا</text>
    """


def v_attention(a: str, s: str, _: int) -> str:
    rays = "".join(
        f'<line x1="{152 + 58 * math.cos(math.radians(d)):.1f}" y1="{72 + 46 * math.sin(math.radians(d)):.1f}" x2="{152 + 82 * math.cos(math.radians(d)):.1f}" y2="{72 + 64 * math.sin(math.radians(d)):.1f}" stroke="{a}" stroke-width=".8" opacity=".55"/>'
        f'<circle cx="{152 + 86 * math.cos(math.radians(d)):.1f}" cy="{72 + 68 * math.sin(math.radians(d)):.1f}" r="2.4" fill="{a}" opacity=".6"/>'
        for d in range(0, 360, 30)
    )
    return f"""
    {rays}
    <circle cx="152" cy="72" r="18" fill="{s}" fill-opacity=".35" stroke="{a}" stroke-width="1.5"/>
    <circle cx="152" cy="72" r="8" fill="{a}" fill-opacity=".25"/>
    <text x="152" y="146" text-anchor="middle" fill="#dbe7ff" font-size="11">توجه جمعی</text>
    """


def v_vision(a: str, s: str, variant: int) -> str:
    if variant == 1:
        return f"""
        <circle cx="88" cy="72" r="8" fill="{a}"/>
        <path d="M96 72l143-43M96 72l143 43M96 72h143" stroke="{a}" stroke-width="1.2" opacity=".7"/>
        <path d="M84 41a38 38 0 0 1 0 62" fill="none" stroke="{a}" stroke-width="1.4" stroke-dasharray="4 4"/>
        <text x="180" y="34" fill="#dbe7ff" font-size="10">جلوی دید</text>
        <text x="174" y="128" fill="#dbe7ff" font-size="10" opacity=".65">پشت سر</text>
        """
    if variant == 2:
        return f"""
        <circle cx="150" cy="72" r="52" fill="{s}" fill-opacity=".16" stroke="{a}" stroke-width="1.4"/>
        <ellipse cx="150" cy="72" rx="52" ry="20" fill="none" stroke="{a}" stroke-width=".9" opacity=".85"/>
        <ellipse cx="150" cy="72" rx="20" ry="52" fill="none" stroke="{a}" stroke-width=".9" opacity=".85"/>
        <circle cx="150" cy="72" r="4" fill="{a}"/>
        <path d="M104 48c26-16 66-15 92 2M104 96c26 16 66 15 92-2" fill="none" stroke="{a}" stroke-width="1" opacity=".65"/>
        <text x="150" y="142" text-anchor="middle" fill="#dbe7ff" font-size="11">دید کروی</text>
        """
    cx, cy, r = 132.0, 70.0, 56.0
    start = polar(cx, cy, r, -110)
    end = polar(cx, cy, r, 110)
    return f"""
    <circle cx="{cx}" cy="{cy}" r="{r}" fill="none" stroke="{a}" stroke-width="1" stroke-dasharray="4 5" opacity=".55"/>
    <path d="M{start[0]:.1f} {start[1]:.1f}A{r} {r} 0 1 1 {end[0]:.1f} {end[1]:.1f}" fill="none" stroke="{a}" stroke-width="2"/>
    <circle cx="{cx}" cy="{cy}" r="4" fill="{a}"/>
    <text x="132" y="142" text-anchor="middle" fill="#dbe7ff" font-size="11">۲۲۰ درجه</text>
    <text x="226" y="46" fill="#dbe7ff" font-size="10" opacity=".6">۳۶۰°</text>
    """


def v_point(a: str, s: str, _: int) -> str:
    return f"""
    <circle cx="150" cy="70" r="7" fill="{a}"/>
    <circle cx="150" cy="70" r="24" fill="none" stroke="{a}" stroke-width="1" opacity=".7"/>
    <circle cx="150" cy="70" r="46" fill="none" stroke="{a}" stroke-width=".8" opacity=".4" stroke-dasharray="3 5"/>
    <circle cx="150" cy="70" r="68" fill="none" stroke="{a}" stroke-width=".7" opacity=".2" stroke-dasharray="3 7"/>
    <text x="150" y="146" text-anchor="middle" fill="#dbe7ff" font-size="11">نقطهٔ آگاهی</text>
    """


def v_mirror(a: str, s: str, variant: int) -> str:
    if variant:
        return f"""
        <circle cx="150" cy="70" r="44" fill="none" stroke="{a}" stroke-width="1.2" stroke-dasharray="4 5" opacity=".65"/>
        <path d="M150 18v104" stroke="{a}" stroke-width="1.2" stroke-dasharray="3 4" opacity=".5"/>
        <path d="M78 40c36 26 74 26 110 0M78 100c36-26 74-26 110 0" fill="none" stroke="{a}" stroke-width="1.2"/>
        <circle cx="150" cy="70" r="4" fill="{a}"/>
        <text x="50" y="44" fill="#dbe7ff" font-size="10">چپ</text>
        <text x="50" y="108" fill="#dbe7ff" font-size="10">راست</text>
        <text x="206" y="44" fill="#dbe7ff" font-size="10" opacity=".7">راست</text>
        <text x="206" y="108" fill="#dbe7ff" font-size="10" opacity=".7">چپ</text>
        """
    return f"""
    <path d="M150 16v108" stroke="{a}" stroke-width="1.2" stroke-dasharray="4 5" opacity=".6"/>
    <path d="M68 46h164M68 94h164" stroke="{a}" stroke-width="1.1" opacity=".55"/>
    <path d="M78 40l44 64M122 40 78 104" fill="none" stroke="{a}" stroke-width="1.3"/>
    <circle cx="78" cy="40" r="4" fill="{a}"/><circle cx="122" cy="40" r="4" fill="{a}" opacity=".6"/>
    <text x="62" y="126" fill="#dbe7ff" font-size="10">چپ</text>
    <text x="206" y="126" fill="#dbe7ff" font-size="10" opacity=".7">راست</text>
    """


def v_machine(a: str, s: str, variant: int) -> str:
    nodes = [(60, 58), (92, 40), (120, 66), (90, 88), (146, 82), (70, 106)]
    links = "".join(
        f'<line x1="{nodes[i][0]}" y1="{nodes[i][1]}" x2="{nodes[j][0]}" y2="{nodes[j][1]}" stroke="{a}" stroke-width=".8" opacity=".45"/>'
        for i, j in [(0, 1), (1, 2), (1, 3), (2, 4), (3, 4), (3, 5)]
    )
    dots = "".join(f'<circle cx="{x}" cy="{y}" r="4" fill="{a}" opacity=".6"/>' for x, y in nodes)
    if variant:
        return f"""
        <rect x="56" y="34" width="96" height="88" rx="12" fill="{s}" fill-opacity=".2" stroke="{a}" stroke-width="1.2"/>
        {links}{dots}
        <path d="M188 34h64v88h-64z" fill="none" stroke="{a}" stroke-width="1.2" opacity=".7"/>
        <path d="M188 56h64M188 78h64M188 100h64M210 34v88M232 34v88" stroke="{a}" stroke-width=".7" opacity=".4"/>
        <text x="104" y="142" text-anchor="middle" fill="#dbe7ff" font-size="10">ناخودآگاه</text>
        <text x="220" y="142" text-anchor="middle" fill="#dbe7ff" font-size="10" opacity=".7">خودآگاه</text>
        """
    return f"""
    <rect x="48" y="28" width="118" height="94" rx="14" fill="{s}" fill-opacity=".18" stroke="{a}" stroke-width="1.2"/>
    {links}{dots}
    <rect x="194" y="54" width="54" height="44" rx="6" fill="none" stroke="{a}" stroke-width="1.2"/>
    <path d="M194 66h54M194 78h54M206 54v44M220 54v44M234 54v44" stroke="{a}" stroke-width=".8" opacity=".5"/>
    <text x="106" y="142" text-anchor="middle" fill="#dbe7ff" font-size="10">شبکهٔ تصویرسازی</text>
    """


def v_factors(a: str, s: str, variant: int) -> str:
    if variant:
        return f"""
        <path d="M54 78c18-42 52 36 78-6s48 34 76-2 32 30 38 2" fill="none" stroke="{a}" stroke-width="1.4" opacity=".75"/>
        <path d="M58 116c38-30 62 24 94-12s52 30 82-8" fill="none" stroke="{a}" stroke-width="1" opacity=".45" stroke-dasharray="4 4"/>
        <circle cx="112" cy="64" r="4" fill="{a}"/><circle cx="166" cy="72" r="4" fill="{a}" opacity=".7"/>
        <text x="150" y="144" text-anchor="middle" fill="#dbe7ff" font-size="11">ترکیب عوامل</text>
        """
    points = [(150, 72), (150, 22), (198, 48), (198, 98), (150, 122), (102, 98), (102, 48)]
    links = "".join(
        f'<line x1="150" y1="72" x2="{x}" y2="{y}" stroke="{a}" stroke-width=".9" opacity=".45"/>' for x, y in points[1:]
    )
    nodes = "".join(
        f'<circle cx="{x}" cy="{y}" r="12" fill="{s}" fill-opacity=".25" stroke="{a}" stroke-width="1.1"/>'
        f'<text x="{x}" y="{y + 4}" text-anchor="middle" fill="#dbe7ff" font-size="10">{i}</text>'
        for i, (x, y) in enumerate(points[1:], 1)
    )
    return f"""
    {links}
    <circle cx="150" cy="72" r="19" fill="{s}" fill-opacity=".3" stroke="{a}" stroke-width="1.5"/>
    {nodes}
    """


def v_doors(a: str, s: str, variant: int) -> str:
    if variant == 1:
        return f"""
        <path d="M36 118h228" stroke="{a}" stroke-width="1.4"/>
        <rect x="72" y="38" width="42" height="80" fill="{s}" fill-opacity=".2" stroke="{a}" stroke-width="1.2"/>
        <rect x="172" y="38" width="42" height="80" fill="{s}" fill-opacity=".2" stroke="{a}" stroke-width="1.2" stroke-dasharray="5 5"/>
        <path d="M52 130c26-34 44-56 62-62M142 130c18-28 34-46 50-52" fill="none" stroke="{a}" stroke-width="1.1" opacity=".65" stroke-dasharray="4 4"/>
        <text x="93" y="146" text-anchor="middle" fill="#dbe7ff" font-size="10">درِ واقعی</text>
        <text x="193" y="146" text-anchor="middle" fill="#dbe7ff" font-size="10" opacity=".7">درِ دیگر</text>
        """
    if variant == 2:
        return f"""
        <path d="M36 118h228" stroke="{a}" stroke-width="1.4"/>
        <rect x="82" y="34" width="48" height="84" rx="4" fill="{s}" fill-opacity=".22" stroke="{a}" stroke-width="1.4"/>
        <path d="M106 34v84" stroke="{a}" stroke-width=".8" opacity=".5"/>
        <path d="M30 132c42-38 54-78 48-96M226 130c-30-24-48-54-54-80" fill="none" stroke="{a}" stroke-width="1" opacity=".45" stroke-dasharray="4 5"/>
        <circle cx="54" cy="48" r="2.5" fill="{a}"/><circle cx="230" cy="46" r="2.5" fill="{a}"/>
        <text x="150" y="148" text-anchor="middle" fill="#dbe7ff" font-size="11">جهانِ پشتِ در</text>
        """
    if variant == 3:
        return f"""
        <path d="M36 118h228" stroke="{a}" stroke-width="1.4"/>
        <rect x="58" y="42" width="34" height="76" fill="none" stroke="{a}" stroke-width="1.1" opacity=".6"/>
        <rect x="112" y="54" width="34" height="64" fill="none" stroke="{a}" stroke-width="1.1" opacity=".8"/>
        <rect x="166" y="34" width="34" height="84" fill="none" stroke="{a}" stroke-width="1.3"/>
        <path d="M36 128c50-18 94-18 150 0" fill="none" stroke="{a}" stroke-width="1" opacity=".5" stroke-dasharray="4 5"/>
        <text x="150" y="148" text-anchor="middle" fill="#dbe7ff" font-size="10">گونه‌های جابه‌جایی</text>
        """
    return f"""
    <path d="M36 118h228" stroke="{a}" stroke-width="1.4"/>
    <rect x="72" y="38" width="44" height="80" fill="{s}" fill-opacity=".2" stroke="{a}" stroke-width="1.2"/>
    <rect x="170" y="58" width="44" height="60" fill="none" stroke="{a}" stroke-width="1.2" stroke-dasharray="5 5"/>
    <path d="M40 134c48-22 76-52 112-74" fill="none" stroke="{a}" stroke-width="1.2" stroke-dasharray="5 5"/>
    <path d="M138 70l16-12 2 18" fill="none" stroke="{a}" stroke-width="1.2"/>
    <text x="94" y="148" text-anchor="middle" fill="#dbe7ff" font-size="10">در</text>
    <text x="192" y="148" text-anchor="middle" fill="#dbe7ff" font-size="10" opacity=".7">دیوار</text>
    """


def v_hand(a: str, s: str, variant: int) -> str:
    palm = "M88 124V78c0-9 12-9 12 0v18-30c0-9 12-9 12 0v30-38c0-9 12-9 12 0v38-28c0-9 12-9 12 0v32c0 16-10 34-30 34h-8c-12 0-20-8-20-20Z"
    if variant:
        return f"""
        <path d="{palm}" fill="{s}" fill-opacity=".2" stroke="{a}" stroke-width="1.3"/>
        <circle cx="176" cy="54" r="3" fill="{a}"/><circle cx="198" cy="44" r="2" fill="{a}" opacity=".7"/>
        <circle cx="212" cy="66" r="2.5" fill="{a}" opacity=".5"/><circle cx="190" cy="78" r="1.5" fill="{a}" opacity=".6"/>
        <path d="M154 70c18-14 38-20 56-16" fill="none" stroke="{a}" stroke-width="1" stroke-dasharray="3 4" opacity=".7"/>
        <text x="122" y="146" text-anchor="middle" fill="#dbe7ff" font-size="11">نگاه آگاهانه</text>
        """
    return f"""
    <path d="{palm}" fill="{s}" fill-opacity=".2" stroke="{a}" stroke-width="1.3"/>
    <path d="M136 56c18-18 38-26 62-24" fill="none" stroke="{a}" stroke-width="1" stroke-dasharray="3 4" opacity=".7"/>
    <circle cx="204" cy="32" r="3" fill="{a}"/><circle cx="224" cy="42" r="2" fill="{a}" opacity=".6"/>
    <circle cx="214" cy="58" r="2.4" fill="{a}" opacity=".5"/><circle cx="232" cy="66" r="1.5" fill="{a}" opacity=".4"/>
    <text x="122" y="146" text-anchor="middle" fill="#dbe7ff" font-size="11">دست و بدن ذهنی</text>
    """


def v_crystal(a: str, s: str, variant: int) -> str:
    if variant:
        return f"""
        <path d="M150 28l38 34-38 72-38-72Z" fill="{s}" fill-opacity=".2" stroke="{a}" stroke-width="1.4"/>
        <path d="M112 62h76M150 28v106" stroke="{a}" stroke-width=".8" opacity=".5"/>
        <circle cx="150" cy="70" r="48" fill="none" stroke="{a}" stroke-width=".8" stroke-dasharray="4 6" opacity=".4"/>
        <path d="M194 34c18 10 26 26 24 44" fill="none" stroke="{a}" stroke-width="1.2" opacity=".7"/>
        <text x="150" y="148" text-anchor="middle" fill="#dbe7ff" font-size="11">ماندگاری</text>
        """
    return f"""
    <path d="M150 28l38 34-38 72-38-72Z" fill="{s}" fill-opacity=".2" stroke="{a}" stroke-width="1.4"/>
    <path d="M112 62h76M150 28v106" stroke="{a}" stroke-width=".8" opacity=".5"/>
    <path d="M66 46c22-14 44-14 66 0" fill="none" stroke="{a}" stroke-width="1" opacity=".55"/>
    <path d="M66 96c22 14 44 14 66 0" fill="none" stroke="{a}" stroke-width="1" opacity=".4"/>
    <circle cx="150" cy="70" r="4" fill="{a}"/>
    <text x="150" y="148" text-anchor="middle" fill="#dbe7ff" font-size="11">آفرینش آگاهانه</text>
    """


def v_body(a: str, s: str, variant: int) -> str:
    chakras = "".join(
        f'<circle cx="150" cy="{y}" r="4" fill="{a}" opacity="{op}"/>'
        for y, op in [(48, .9), (72, .75), (96, .6), (116, .45)]
    )
    if variant == 1:
        return f"""
        <circle cx="150" cy="44" r="15" fill="{s}" fill-opacity=".2" stroke="{a}" stroke-width="1.2"/>
        <path d="M150 59v44M126 74l24 10 24-10M138 116l12 18 12-18" fill="none" stroke="{a}" stroke-width="1.2" opacity=".8"/>
        <path d="M118 42c-22 14-26 52 4 80M182 42c22 14 26 52-4 80" fill="none" stroke="{a}" stroke-width="1" stroke-dasharray="4 4" opacity=".6"/>
        {chakras}
        <text x="150" y="150" text-anchor="middle" fill="#dbe7ff" font-size="11">کنترل آگاهانه</text>
        """
    if variant == 2:
        return f"""
        <circle cx="150" cy="44" r="15" fill="{s}" fill-opacity=".2" stroke="{a}" stroke-width="1.2"/>
        <path d="M150 59v44M126 74l24 10 24-10M138 116l12 18 12-18" fill="none" stroke="{a}" stroke-width="1.2" opacity=".8"/>
        {chakras}
        <path d="M106 60c-12 24-8 52 10 66M194 60c12 24 8 52-10 66" fill="none" stroke="{a}" stroke-width="1" opacity=".5"/>
        <text x="150" y="150" text-anchor="middle" fill="#dbe7ff" font-size="11">چاکرا و بدن اتریک</text>
        """
    return f"""
    <circle cx="150" cy="44" r="15" fill="{s}" fill-opacity=".2" stroke="{a}" stroke-width="1.2"/>
    <path d="M150 59v44M126 74l24 10 24-10M138 116l12 18 12-18" fill="none" stroke="{a}" stroke-width="1.2" opacity=".8"/>
    <ellipse cx="150" cy="82" rx="58" ry="60" fill="none" stroke="{a}" stroke-width="1" stroke-dasharray="4 5" opacity=".45"/>
    <ellipse cx="150" cy="82" rx="76" ry="72" fill="none" stroke="{a}" stroke-width=".8" stroke-dasharray="3 7" opacity=".22"/>
    <text x="150" y="150" text-anchor="middle" fill="#dbe7ff" font-size="11">شارژ و گسترش</text>
    """


def v_modes(a: str, s: str, variant: int) -> str:
    labels = ["OOBE", "اختری", "شفاف"]
    icons = [
        f'<circle cx="{64 + i * 86}" cy="64" r="14" fill="none" stroke="{a}" stroke-width="1.4"/>'
        f'<circle cx="{64 + i * 86}" cy="64" r="5" fill="{a}" opacity=".55"/>'
        for i in range(3)
    ]
    if variant >= 3:
        active = 2 if variant in (3, 4) else -1
        panels = "".join(
            f'<rect x="{34 + i * 80}" y="24" width="66" height="88" rx="9" fill="{s}" fill-opacity="{0.24 if active == -1 else (0.28 if i == active else 0.08)}" stroke="{a}" stroke-width="{1.2 if active == -1 else (1.5 if i == active else 1)}" opacity="{1 if active in (-1, i) else .55}"/>'
            for i in range(3)
        )
        return f"""
        {panels}
        {''.join(icons)}
        <text x="67" y="128" text-anchor="middle" fill="#dbe7ff" font-size="9">OOBE</text>
        <text x="147" y="128" text-anchor="middle" fill="#dbe7ff" font-size="9">اختری</text>
        <text x="227" y="128" text-anchor="middle" fill="#dbe7ff" font-size="9">شفاف</text>
        <text x="150" y="148" text-anchor="middle" fill="#dbe7ff" font-size="10" opacity=".75">هر سه، یک پیوستار</text>
        """
    panels = "".join(
        f'<rect x="{34 + i * 80}" y="24" width="66" height="88" rx="9" fill="{s}" fill-opacity="{0.28 if i == variant else 0.08}" stroke="{a}" stroke-width="{1.5 if i == variant else 1}" opacity="{1 if i == variant else .55}"/>'
        for i in range(3)
    )
    return f"""
    {panels}
    {''.join(icons)}
    <text x="67" y="128" text-anchor="middle" fill="#dbe7ff" font-size="9">OOBE</text>
    <text x="147" y="128" text-anchor="middle" fill="#dbe7ff" font-size="9">اختری</text>
    <text x="227" y="128" text-anchor="middle" fill="#dbe7ff" font-size="9">شفاف</text>
    """


def v_framework(a: str, s: str, _: int) -> str:
    return f"""
    <rect x="48" y="18" width="204" height="108" rx="14" fill="{s}" fill-opacity=".08" stroke="{a}" stroke-width="1" opacity=".55"/>
    <rect x="68" y="34" width="164" height="76" rx="11" fill="{s}" fill-opacity=".14" stroke="{a}" stroke-width="1.1" opacity=".75"/>
    <rect x="90" y="50" width="120" height="44" rx="9" fill="{s}" fill-opacity=".24" stroke="{a}" stroke-width="1.3"/>
    <text x="150" y="38" text-anchor="middle" fill="#dbe7ff" font-size="9">جهان مادی</text>
    <text x="150" y="76" text-anchor="middle" fill="#dbe7ff" font-size="10">حائل اتریک</text>
    <text x="150" y="110" text-anchor="middle" fill="#dbe7ff" font-size="10">اختری</text>
    """


def v_focus(a: str, s: str, variant: int) -> str:
    if variant == 1:
        return f"""
        <circle cx="178" cy="68" r="38" fill="none" stroke="{a}" stroke-width="1.2" stroke-dasharray="4 4" opacity=".6"/>
        <circle cx="178" cy="68" r="18" fill="none" stroke="{a}" stroke-width="1.4"/>
        <circle cx="178" cy="68" r="4" fill="{a}"/>
        <path d="M48 112c26-18 44-26 70-26" fill="none" stroke="{a}" stroke-width="1.1" stroke-dasharray="4 4" opacity=".7"/>
        <circle cx="74" cy="40" r="2.4" fill="{a}"/><circle cx="112" cy="30" r="2" fill="{a}" opacity=".6"/>
        <text x="150" y="148" text-anchor="middle" fill="#dbe7ff" font-size="10">آزمون بیرونی</text>
        """
    if variant == 2:
        return f"""
        <circle cx="150" cy="68" r="34" fill="none" stroke="{a}" stroke-width="1.1" opacity=".45"/>
        <circle cx="150" cy="68" r="22" fill="none" stroke="{a}" stroke-width="1.4"/>
        <circle cx="150" cy="68" r="6" fill="{a}"/>
        <path d="M80 40l38 24M220 40l-38 24M80 98l38-24M220 98l-38-24" stroke="{a}" stroke-width=".9" opacity=".45"/>
        <text x="150" y="146" text-anchor="middle" fill="#dbe7ff" font-size="10">تمرکز، دید روبه‌رو</text>
        """
    return f"""
    <circle cx="166" cy="68" r="40" fill="none" stroke="{a}" stroke-width="1.1" opacity=".55"/>
    <circle cx="166" cy="68" r="22" fill="none" stroke="{a}" stroke-width="1.4"/>
    <circle cx="166" cy="68" r="5" fill="{a}"/>
    <path d="M46 68h76" stroke="{a}" stroke-width="1.5"/>
    <path d="M112 60l12 8-12 8" fill="none" stroke="{a}" stroke-width="1.5"/>
    <circle cx="66" cy="38" r="2.4" fill="{a}" opacity=".6"/><circle cx="92" cy="108" r="2" fill="{a}" opacity=".4"/>
    <text x="150" y="146" text-anchor="middle" fill="#dbe7ff" font-size="10">لنگر تمرکز</text>
    """


VISUALS = {
    "mesh": v_mesh,
    "blobs": v_blobs,
    "camera": v_camera,
    "theater": v_theater,
    "imprint": v_imprint,
    "layers": v_layers,
    "house": v_house,
    "attention": v_attention,
    "vision": v_vision,
    "point": v_point,
    "mirror": v_mirror,
    "machine": v_machine,
    "factors": v_factors,
    "doors": v_doors,
    "hand": v_hand,
    "crystal": v_crystal,
    "body": v_body,
    "modes": v_modes,
    "framework": v_framework,
    "focus": v_focus,
}


def card(index: int, section: str, title: str, keywords: str, template: str, variant: int) -> tuple[str, str, str]:
    accent, secondary = PALETTES[(index - 1) % len(PALETTES)]
    rng = random.Random(index * 131 + 7)
    stars = "".join(
        f'<circle cx="{rng.randint(8, 712)}" cy="{rng.randint(8, 192)}" r="{rng.choice([0.7, 1.0, 1.3])}" fill="#fff" opacity=".12"/>'
        for _ in range(10)
    )
    visual = VISUALS[template](accent, secondary, variant)
    mobile_rng = random.Random(index * 197 + 11)
    mobile_stars = "".join(
        f'<circle cx="{mobile_rng.randint(8, 352)}" cy="{mobile_rng.randint(8, 292)}" r="{mobile_rng.choice([0.7, 1.0, 1.3])}" fill="#fff" opacity=".12"/>'
        for _ in range(7)
    )
    svg = f"""<svg width="720" height="200" viewBox="0 0 720 200" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="{html.escape(title)}">
<defs><linearGradient id="bg{index}" x1="0" y1="0" x2="1" y2="1">
<stop offset="0" stop-color="#101521"/><stop offset="1" stop-color="{secondary}" stop-opacity=".45"/>
</linearGradient></defs>
<rect width="720" height="200" rx="14" fill="url(#bg{index})" opacity=".6"/>
{stars}
<line x1="320" y1="24" x2="320" y2="176" stroke="{accent}" stroke-width="1" opacity=".18"/>
<g transform="translate(20,24)">{visual}</g>
<text x="512" y="34" text-anchor="middle" fill="{accent}" font-size="11">تصویر {index} · {html.escape(section)}</text>
<text x="512" y="66" text-anchor="middle" fill="#eef4ff" font-size="23" font-weight="700">{html.escape(title)}</text>
<text x="512" y="90" text-anchor="middle" fill="#a9bad2" font-size="12">{html.escape(keywords)}</text>
<text x="512" y="174" text-anchor="middle" fill="#71839e" font-size="10">طرحوارهٔ مفهومی · نه شاهد تجربی</text>
</svg>"""
    svg_mobile = f"""<svg width="360" height="300" viewBox="0 0 360 300" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="{html.escape(title)}">
<defs><linearGradient id="bgm{index}" x1="0" y1="0" x2="1" y2="1">
<stop offset="0" stop-color="#101521"/><stop offset="1" stop-color="{secondary}" stop-opacity=".45"/>
</linearGradient></defs>
<rect width="360" height="300" rx="14" fill="url(#bgm{index})" opacity=".6"/>
{mobile_stars}
<g transform="translate(20,10)">{visual}</g>
<line x1="22" y1="182" x2="338" y2="182" stroke="{accent}" stroke-width="1" opacity=".18"/>
<text x="180" y="206" text-anchor="middle" fill="{accent}" font-size="10.5">تصویر {index} · {html.escape(section)}</text>
<text x="180" y="235" text-anchor="middle" fill="#eef4ff" font-size="20" font-weight="700">{html.escape(title)}</text>
<text x="180" y="258" text-anchor="middle" fill="#a9bad2" font-size="11">{html.escape(keywords)}</text>
<text x="180" y="284" text-anchor="middle" fill="#71839e" font-size="9">طرحوارهٔ مفهومی · نه شاهد تجربی</text>
</svg>"""
    caption = f"تصویر {index} — {title}"
    return svg, svg_mobile, caption


def build(doc: dict[str, Any]) -> dict[str, Any]:
    paragraphs = [block for block in doc["blocks"] if block.get("type") == "paragraph"]
    if len(paragraphs) != len(ILLUSTRATIONS):
        raise ValueError(f"expected {len(ILLUSTRATIONS)} paragraphs, found {len(paragraphs)}")

    blocks: list[dict[str, Any]] = []
    index = 0
    for block in doc["blocks"]:
        if block.get("type") == "diagram" and block.get("concept_visual"):
            continue
        blocks.append(block)
        if block.get("type") == "paragraph":
            section, title, keywords, template, variant = ILLUSTRATIONS[index]
            svg, svg_mobile, caption = card(index + 1, section, title, keywords, template, variant)
            blocks.append(
                {
                    "type": "diagram",
                    "svg": svg,
                    "svg_mobile": svg_mobile,
                    "caption": caption,
                    "concept_visual": True,
                }
            )
            index += 1
    out = dict(doc)
    out["blocks"] = blocks
    return out


def main() -> None:
    parser = argparse.ArgumentParser(description="تصویرسازی مفهومی برای هر پاراگراف")
    parser.add_argument("--input", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    doc = json.loads(args.input.read_text(encoding="utf-8"))
    out = build(doc)
    args.output.write_text(json.dumps(out, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"wrote {args.output}: {len(out['blocks'])} blocks")


if __name__ == "__main__":
    main()
