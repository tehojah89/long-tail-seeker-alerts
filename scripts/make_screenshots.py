#!/usr/bin/env python3
"""Render phone screenshots of the TailAlert UI with the real bundled
CoinGecko snapshot data (emulator unavailable in this VM: no KVM)."""
import json
import os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.expanduser("~/workspace/superteam/long-tail-seeker-alerts")
data = json.load(open(os.path.join(ROOT, "app/src/main/assets/coins.json")))
coins = sorted(data["coins"], key=lambda c: abs(c["change24h"]), reverse=True)
W, H = 720, 1440
BG = (250, 248, 255)
CARD = (255, 255, 255)
INK = (28, 27, 31)
MUTED = (110, 108, 120)
GREEN = (27, 138, 60)
RED = (198, 40, 40)
PRIMARY = (103, 80, 164)
FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
FONTB = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"


def font(size, bold=False):
    return ImageFont.truetype(FONTB if bold else FONT, size)


def price(p):
    if p >= 100:
        return f"${p:,.2f}"
    if p >= 1:
        return f"${p:.4f}"
    if p >= 0.01:
        return f"${p:.5f}"
    return "$" + f"{p:.8f}".rstrip("0").rstrip(".")


def base(tab):
    img = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, W, 110], fill=(243, 237, 247))
    d.text((32, 38), "TailAlert — Solana long-tail movers", font=font(30, True), fill=INK)
    # bottom nav
    d.rectangle([0, H - 120, W, H], fill=(243, 237, 247))
    for i, label in enumerate(["Movers", "Alerts", "Wallet"]):
        x = 80 + i * 240
        col = PRIMARY if i == tab else MUTED
        d.ellipse([x + 30, H - 100, x + 70, H - 60], fill=col)
        d.text((x, H - 50), label, font=font(26, i == tab), fill=col)
    d.text((32, H - 165), "Data: CoinGecko · long-tail Solana ecosystem coins,", font=font(22), fill=MUTED)
    d.text((32, H - 135), "market cap $1M–$750M", font=font(22), fill=MUTED)
    return img, d


def card(d, y, h=150):
    d.rounded_rectangle([32, y, W - 32, y + h], radius=24, fill=CARD, outline=(230, 225, 240))


# --- Movers ---
img, d = base(0)
d.text((32, 134), f"Snapshot {data['fetchedAt'][:10]}", font=font(24), fill=MUTED)
d.rounded_rectangle([W - 190, 122, W - 32, 172], radius=25, outline=PRIMARY, width=2)
d.text((W - 165, 134), "Refresh", font=font(24), fill=PRIMARY)
d.rounded_rectangle([32, 190, W - 32, 262], radius=16, outline=(160, 155, 175), width=2)
d.text((52, 210), "Search 80 long-tail coins", font=font(26), fill=MUTED)
y = 285
for c in coins[:6]:
    card(d, y)
    p = price(c["price"])
    name = f"{c['symbol']} · {c['name']}"
    while d.textlength(name, font=font(28, True)) > W - 112 - d.textlength(p, font=font(28, True)) - 16 and len(name) > 4:
        name = name[:-2]
    d.text((56, y + 18), name, font=font(28, True), fill=INK)
    d.text((W - 56 - d.textlength(p, font=font(28, True)), y + 18), p, font=font(28, True), fill=INK)
    for j, (label, val) in enumerate([("24h", c["change24h"]), ("7d", c["change7d"])]):
        col = GREEN if val >= 0 else RED
        d.text((56 + j * 190, y + 62), f"{label} {val:+.1f}%", font=font(27, True), fill=col)
    meta = f"mcap ${c['marketCap']//1_000_000}M · vol ${c['volume24h']//1_000_000}M"
    d.text((W - 56 - d.textlength(meta, font=font(22)), y + 66), meta, font=font(22), fill=MUTED)
    d.text((56, y + 105), "Tap to set a price alert", font=font(23), fill=PRIMARY)
    y += 168
os.makedirs(os.path.join(ROOT, "docs/screenshots"), exist_ok=True)
img.save(os.path.join(ROOT, "docs/screenshots/movers.png"))

# --- Alerts ---
img, d = base(1)
d.text((32, 135), "Your price alerts", font=font(34, True), fill=INK)
y = 205
for c, pct in [(coins[0], 3), (coins[2], 5), (coins[4], 10)]:
    card(d, y, 130)
    d.text((56, y + 20), f"{c['symbol']} ±{pct}% / 24h", font=font(29, True), fill=INK)
    d.text((56, y + 68), f"Now {price(c['price'])} · 24h {c['change24h']:+.1f}%", font=font(25), fill=MUTED)
    d.text((W - 150, y + 45), "Delete", font=font(26), fill=PRIMARY)
    y += 148
d.rounded_rectangle([32, y + 10, W - 32, y + 95], radius=42, fill=PRIMARY)
label = "Check alerts now (sends a notification)"
d.text(((W - d.textlength(label, font=font(26, True))) / 2, y + 36), label, font=font(26, True), fill=(255, 255, 255))
d.text((32, y + 130), "Alerts are evaluated on-device against CoinGecko", font=font(24), fill=MUTED)
d.text((32, y + 165), "data — no account, no server, no API key in the app.", font=font(24), fill=MUTED)
img.save(os.path.join(ROOT, "docs/screenshots/alerts.png"))

# --- Wallet ---
img, d = base(2)
d.text((W / 2, 420), "Your Solana wallet", font=font(40, True), fill=INK, anchor="mm")
lines = ["Connect with Seeker Connect (Mobile Wallet",
         "Adapter, devnet). TailAlert never asks for your",
         "seed phrase and never moves funds."]
for i, line in enumerate(lines):
    d.text((W / 2, 490 + i * 42), line, font=font(27), fill=MUTED, anchor="mm")
d.rounded_rectangle([140, 660, W - 140, 750], radius=45, fill=(20, 20, 20))
d.text((W / 2, 705), "Connect Wallet", font=font(30, True), fill=(255, 255, 255), anchor="mm")
img.save(os.path.join(ROOT, "docs/screenshots/wallet.png"))
print("screenshots written")
