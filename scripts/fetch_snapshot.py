#!/usr/bin/env python3
"""Fetch a real CoinGecko snapshot for the TailAlert Android app.

Reads the API key from stdin (piped from the vault) so it never appears in
argv, logs, or the repo. Writes app/src/main/assets/coins.json.
"""
import json
import sys
import urllib.request
from datetime import datetime, timezone

key = sys.stdin.read().strip()
assert key, "no key on stdin"

def get(path):
    req = urllib.request.Request(
        "https://pro-api.coingecko.com/api/v3" + path,
        headers={"x-cg-pro-api-key": key, "accept": "application/json"},
    )
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.load(r)

coins = []
for page in (1, 2):
    coins += get(
        "/coins/markets?vs_currency=usd&category=solana-ecosystem"
        "&order=market_cap_desc&per_page=250&page=%d"
        "&price_change_percentage=24h,7d" % page
    )

# Long tail: skip the mega caps, keep liquid small/mid caps.
tail = [
    c for c in coins
    if c.get("market_cap") and 1_000_000 <= c["market_cap"] <= 750_000_000
    and (c.get("total_volume") or 0) >= 50_000
    and c.get("current_price")
]
tail.sort(key=lambda c: c["market_cap"], reverse=True)
picked = tail[:80]

out = {
    "source": "CoinGecko",
    "fetchedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
    "coins": [
        {
            "id": c["id"],
            "symbol": c["symbol"].upper(),
            "name": c["name"],
            "price": c["current_price"],
            "change24h": c.get("price_change_percentage_24h_in_currency") or 0.0,
            "change7d": c.get("price_change_percentage_7d_in_currency") or 0.0,
            "marketCap": c["market_cap"],
            "volume24h": c.get("total_volume") or 0,
            "rank": c.get("market_cap_rank") or 0,
        }
        for c in picked
    ],
}

dest = "app/src/main/assets/coins.json"
import os
os.makedirs(os.path.dirname(dest), exist_ok=True)
with open(dest, "w") as f:
    json.dump(out, f, indent=1)
movers = sorted(out["coins"], key=lambda c: abs(c["change24h"]), reverse=True)[:5]
print(f"wrote {dest}: {len(out['coins'])} coins, fetched {out['fetchedAt']}")
for m in movers:
    print(f"  {m['symbol']:10s} ${m['price']:.6g} 24h {m['change24h']:+.1f}% mcap ${m['marketCap']/1e6:.0f}M")
