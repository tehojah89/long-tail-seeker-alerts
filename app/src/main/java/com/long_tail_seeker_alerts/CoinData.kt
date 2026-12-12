package com.long_tail_seeker_alerts

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Coin(
    val id: String,
    val symbol: String,
    val name: String,
    val price: Double,
    val change24h: Double,
    val change7d: Double,
    val marketCap: Long,
    val volume24h: Long,
    val rank: Int,
)

data class CoinSnapshot(
    val fetchedAt: String,
    val coins: List<Coin>,
    val live: Boolean,
)

object CoinData {

    /** Bundled real CoinGecko snapshot (assets/coins.json), works offline. */
    fun loadBundled(context: Context): CoinSnapshot {
        val text = context.assets.open("coins.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val arr = root.getJSONArray("coins")
        val coins = List(arr.length()) { i ->
            val c = arr.getJSONObject(i)
            Coin(
                id = c.getString("id"),
                symbol = c.getString("symbol"),
                name = c.getString("name"),
                price = c.getDouble("price"),
                change24h = c.getDouble("change24h"),
                change7d = c.getDouble("change7d"),
                marketCap = c.getLong("marketCap"),
                volume24h = c.getLong("volume24h"),
                rank = c.getInt("rank"),
            )
        }
        return CoinSnapshot(root.getString("fetchedAt"), coins, live = false)
    }

    /**
     * Keyless live refresh from CoinGecko's public API. No API key ships in
     * the APK; the public endpoint is rate-limited, so failures fall back to
     * the bundled snapshot.
     */
    fun refreshLive(current: CoinSnapshot): CoinSnapshot {
        val ids = current.coins.joinToString(",") { it.id }
        val url = URL(
            "https://api.coingecko.com/api/v3/coins/markets?vs_currency=usd" +
                "&ids=$ids&price_change_percentage=24h,7d"
        )
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("accept", "application/json")
        if (conn.responseCode != 200) error("CoinGecko HTTP ${conn.responseCode}")
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        val arr = org.json.JSONArray(text)
        val byId = current.coins.associateBy { it.id }
        val coins = List(arr.length()) { i ->
            val c = arr.getJSONObject(i)
            val base = byId[c.getString("id")]
            Coin(
                id = c.getString("id"),
                symbol = c.getString("symbol").uppercase(),
                name = c.getString("name"),
                price = c.optDouble("current_price", base?.price ?: 0.0),
                change24h = c.optDouble("price_change_percentage_24h_in_currency", 0.0),
                change7d = c.optDouble("price_change_percentage_7d_in_currency", 0.0),
                marketCap = c.optLong("market_cap", base?.marketCap ?: 0),
                volume24h = c.optLong("total_volume", base?.volume24h ?: 0),
                rank = c.optInt("market_cap_rank", base?.rank ?: 0),
            )
        }
        return CoinSnapshot(
            fetchedAt = java.time.Instant.now().toString(),
            coins = coins.ifEmpty { current.coins },
            live = true,
        )
    }
}
