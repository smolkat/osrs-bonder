package com.smolkat.osrsbonder.data

import com.smolkat.osrsbonder.core.ItemQuote
import com.smolkat.osrsbonder.core.OsrsMath
import com.smolkat.osrsbonder.core.PricePoint
import com.smolkat.osrsbonder.core.Skill
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class LiveMarketSnapshot(
    val quotes: Map<Int, ItemQuote>,
    val bondHistory6h: List<PricePoint>,
    val fetchedAtMs: Long,
    val itemCount: Int
)

object WikiPriceClient {
    private const val BASE_URL = "https://prices.runescape.wiki/api/v1/osrs"
    private const val USER_AGENT = "OSRS-Bonder-Android/1.0 (https://github.com/smolkat/osrs-bonder)"

    private fun httpGet(path: String): String {
        val conn = (URL("$BASE_URL/$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Prices API returned HTTP $code for $path")
            }
            return BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                val sb = StringBuilder(65536)
                val buf = CharArray(8192)
                while (true) {
                    val n = reader.read(buf)
                    if (n < 0) break
                    sb.append(buf, 0, n)
                }
                sb.toString()
            }
        } finally {
            conn.disconnect()
        }
    }

    fun fetchSnapshot(trackedIds: Set<Int>): LiveMarketSnapshot {
        val latestData = JSONObject(httpGet("latest")).optJSONObject("data") ?: JSONObject()
        val h1Data = try {
            JSONObject(httpGet("1h")).optJSONObject("data") ?: JSONObject()
        } catch (_: Exception) {
            JSONObject()
        }
        val h6Data = try {
            JSONObject(httpGet("6h")).optJSONObject("data") ?: JSONObject()
        } catch (_: Exception) {
            JSONObject()
        }
        val h24Data = try {
            JSONObject(httpGet("24h")).optJSONObject("data") ?: JSONObject()
        } catch (_: Exception) {
            JSONObject()
        }

        val quotes = HashMap<Int, ItemQuote>(trackedIds.size + 4)
        var count = 0
        for (id in trackedIds) {
            val k = id.toString()
            val lv = latestData.optJSONObject(k)
            val v1 = h1Data.optJSONObject(k)
            val v6 = h6Data.optJSONObject(k)
            val v24 = h24Data.optJSONObject(k)
            val hi = if (lv != null && !lv.isNull("high")) lv.optLong("high", 0L) else 0L
            val lo = if (lv != null && !lv.isNull("low")) lv.optLong("low", 0L) else 0L
            val hiT = if (lv != null && !lv.isNull("highTime")) lv.optLong("highTime", 0L) else 0L
            val loT = if (lv != null && !lv.isNull("lowTime")) lv.optLong("lowTime", 0L) else 0L
            val q = ItemQuote(
                high = hi,
                low = lo,
                highTimeSec = hiT,
                lowTimeSec = loT,
                avg1hHigh = optPos(v1, "avgHighPrice"),
                avg1hLow = optPos(v1, "avgLowPrice"),
                avg6hHigh = optPos(v6, "avgHighPrice"),
                avg6hLow = optPos(v6, "avgLowPrice"),
                avg24hHigh = optPos(v24, "avgHighPrice"),
                avg24hLow = optPos(v24, "avgLowPrice"),
                vol1hHigh = v1?.optLong("highPriceVolume", 0L)?.coerceAtLeast(0L) ?: 0L,
                vol1hLow = v1?.optLong("lowPriceVolume", 0L)?.coerceAtLeast(0L) ?: 0L,
                vol24hHigh = v24?.optLong("highPriceVolume", 0L)?.coerceAtLeast(0L) ?: 0L,
                vol24hLow = v24?.optLong("lowPriceVolume", 0L)?.coerceAtLeast(0L) ?: 0L
            )
            if (q.high > 0L || q.low > 0L || q.avg24hHigh > 0L || q.avg24hLow > 0L) {
                quotes[id] = q
                count++
            }
        }

        val bondHistory = try {
            fetchTimeseries(OsrsMath.BOND_ITEM_ID, "6h", 120)
        } catch (_: Exception) {
            emptyList()
        }

        return LiveMarketSnapshot(
            quotes = quotes,
            bondHistory6h = bondHistory,
            fetchedAtMs = System.currentTimeMillis(),
            itemCount = count
        )
    }

    fun fetchTimeseries(itemId: Int, timestep: String, maxPoints: Int): List<PricePoint> {
        val arr = JSONObject(httpGet("timeseries?timestep=$timestep&id=$itemId"))
            .optJSONArray("data") ?: JSONArray()
        val start = (arr.length() - maxPoints).coerceAtLeast(0)
        val out = ArrayList<PricePoint>((arr.length() - start).coerceAtLeast(0))
        for (i in start until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val ts = o.optLong("timestamp", 0L)
            if (ts <= 0L) continue
            val lo = if (o.has("avgLowPrice") && !o.isNull("avgLowPrice")) o.optLong("avgLowPrice").takeIf { it > 0L } else null
            val hi = if (o.has("avgHighPrice") && !o.isNull("avgHighPrice")) o.optLong("avgHighPrice").takeIf { it > 0L } else null
            val vl = o.optLong("lowPriceVolume", 0L).coerceAtLeast(0L)
            val vh = o.optLong("highPriceVolume", 0L).coerceAtLeast(0L)
            out.add(PricePoint(ts, lo, hi, vl, vh))
        }
        return out
    }

    private fun optPos(obj: JSONObject?, key: String): Long {
        if (obj == null || !obj.has(key) || obj.isNull(key)) return 0L
        return obj.optLong(key, 0L).coerceAtLeast(0L)
    }
}

object HiscoresClient {
    private const val BASE_URL = "https://secure.runescape.com/m=hiscore_oldschool/index_lite.json?player="
    private const val USER_AGENT = "OSRS-Bonder-Android/1.0"

    fun fetchPlayerLevels(rawRsn: String): Map<Skill, Int> {
        val rsn = rawRsn.trim()
        if (rsn.isEmpty()) throw IllegalArgumentException("Enter a RuneScape username")
        val encoded = URLEncoder.encode(rsn, "UTF-8")
        val conn = (URL("$BASE_URL$encoded").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code == 404) {
                throw IllegalStateException("Player \"$rsn\" was not found on OSRS Hiscores")
            }
            if (code !in 200..299) {
                throw IllegalStateException("Hiscores returned HTTP $code")
            }
            val body = conn.inputStream.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            }
            val arr = JSONObject(body).optJSONArray("skills")
                ?: throw IllegalStateException("Unexpected Hiscores response")
            val levels = HashMap<Skill, Int>(Skill.entries.size)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val sk = Skill.fromName(obj.optString("name")) ?: continue
                val lvl = obj.optInt("level", 1).coerceIn(1, 99)
                levels[sk] = lvl
            }
            return levels
        } finally {
            conn.disconnect()
        }
    }
}
