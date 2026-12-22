package com.smolkat.osrsbonder.data

import android.content.Context
import com.smolkat.osrsbonder.core.EffortLevel
import com.smolkat.osrsbonder.core.RoutineDef
import com.smolkat.osrsbonder.core.RoutineItemFlow
import com.smolkat.osrsbonder.core.RoutineKind
import com.smolkat.osrsbonder.core.Skill
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Loads all 508 non-obsolete OSRS Wiki hourly money makers (Blast Furnace, Processing,
 * Skilling, Collecting, Combat, etc.) from bundled plain JSON asset `moneymakers.json`.
 *
 * Each Wiki hourly guide is normalized into a calm 15-minute micro-session (0.25× hourly flow),
 * and users can customize both the rate multiplier and session length per method.
 */
object MoneyMakerRepository {
    private const val ASSET_NAME = "moneymakers.json"
    private const val DEFAULT_SESSION_MINUTES = 15.0
    private const val HOUR_TO_SESSION = DEFAULT_SESSION_MINUTES / 60.0

    @Volatile
    private var cached: List<RoutineDef>? = null

    fun load(context: Context): List<RoutineDef> {
        cached?.let { return it }
        return synchronized(this) {
            cached?.let { return it }
            val parsed = try {
                val raw = context.assets.open(ASSET_NAME).use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                }
                parseJson(raw)
            } catch (_: Exception) {
                emptyList()
            }
            cached = parsed
            parsed
        }
    }

    fun parseJson(raw: String): List<RoutineDef> {
        val arr = JSONObject(raw).optJSONArray("m") ?: return emptyList()
        val list = ArrayList<RoutineDef>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim()
            val title = o.optString("t", "").trim()
            if (id.isEmpty() || title.isEmpty()) continue
            val cat = o.optString("c", "Misc")
            val members = o.optInt("m", 1) == 1
            val risky = o.optInt("rk", 0) == 1
            val effort = EffortLevel.fromString(o.optString("ef", "Moderate"))
            val kph = o.optDouble("kph", 0.0)
            val kn = o.optString("kn", "")
            val unit = cleanRateUnit(kn)

            val skMap = LinkedHashMap<Skill, Int>()
            val skArr = o.optJSONArray("sk")
            if (skArr != null) {
                for (j in 0 until skArr.length()) {
                    val pair = skArr.optJSONArray(j) ?: continue
                    val sk = Skill.fromName(pair.optString(0, "")) ?: continue
                    val lvl = pair.optInt(1, 1).coerceIn(1, 99)
                    val prev = skMap[sk] ?: 0
                    if (lvl > prev) skMap[sk] = lvl
                }
            }

            val inputs = parseFlows(o.optJSONArray("in"))
            val outputs = parseFlows(o.optJSONArray("out"))
            val isBlastFurnace = title.contains("blast furnace", ignoreCase = true)
            val shortTitle = if (title.length > 32) title.take(30) + "…" else title
            val tip = when {
                isBlastFurnace -> "Set your real bars/hr with Rate — even 15m fits inside a healthy daily cap!"
                effort == EffortLevel.HIGH -> "High focus method — cap sessions to 15m and take an eye break after."
                effort == EffortLevel.LOW -> "Low-effort/AFK — great for a relaxed micro-session while listening to something."
                else -> "Wiki baseline rate shown — tap Rate to match your actual speed & session length."
            }

            list.add(
                RoutineDef(
                    id = id,
                    title = title,
                    shortTitle = shortTitle,
                    kind = RoutineKind.HOURLY_MMG,
                    activeMinutes = DEFAULT_SESSION_MINUTES,
                    cooldownHours = 0.0,
                    membersOnly = members,
                    category = if (isBlastFurnace) "Blast Furnace" else cat,
                    reqSkills = skMap,
                    note = "From OSRS Wiki Money Making Guide (normalized to 15m micro-session).",
                    tip = tip,
                    inputs = inputs,
                    outputs = outputs,
                    effort = effort,
                    baseRate = if (kph > 0.0) kph else 1.0,
                    rateUnit = if (kph > 0.0 && unit.isNotEmpty()) unit else "×",
                    risky = risky
                )
            )
        }
        return list
    }

    private fun parseFlows(arr: JSONArray?): List<RoutineItemFlow> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = ArrayList<RoutineItemFlow>(arr.length())
        for (i in 0 until arr.length()) {
            val f = arr.optJSONArray(i) ?: continue
            val itemId = f.optInt(0, 0)
            val name = f.optString(1, "")
            val qtyPerHour = f.optDouble(2, 0.0)
            val fallbackPrice = f.optLong(3, 0L)
            val exempt = f.optInt(4, 0) == 1
            if (qtyPerHour > 0.0) {
                out.add(
                    RoutineItemFlow(
                        itemId = itemId,
                        name = name,
                        qty = qtyPerHour * HOUR_TO_SESSION,
                        fallbackPrice = fallbackPrice,
                        taxExempt = exempt
                    )
                )
            }
        }
        return out
    }

    private fun cleanRateUnit(raw: String): String {
        val s = raw.trim().lowercase()
        return when {
            s.contains("bar") -> "bars/hr"
            s.contains("kill") -> "kills/hr"
            s.contains("alch") || s.contains("cast") -> "casts/hr"
            s.contains("run") || s.contains("trip") -> "trips/hr"
            s.contains("ore") -> "ores/hr"
            s.contains("log") -> "logs/hr"
            s.contains("fish") -> "fish/hr"
            s.contains("herb") -> "herbs/hr"
            s.contains("action") || s.contains("item") -> "items/hr"
            s.contains("hour") -> "/hr"
            else -> ""
        }
    }
}
