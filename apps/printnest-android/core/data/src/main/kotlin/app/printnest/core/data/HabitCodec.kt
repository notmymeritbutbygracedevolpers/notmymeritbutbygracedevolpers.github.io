package app.printnest.core.data

import app.printnest.core.model.ColorMode
import app.printnest.core.model.PrintHabit
import app.printnest.core.model.PrintPart
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Printing habits as text for the settings file. */
internal object HabitCodec {
    fun write(habits: List<PrintHabit>): String = JSONArray().apply {
        for (h in habits) {
            val parts = JSONArray()
            h.parts.forEach { parts.put(JSONObject().put("copies", it.copies).put("color", it.color == ColorMode.COLOR).put("pages", it.pages).put("mono", it.mono)) }
            put(JSONObject().put("kind", h.kind).put("parts", parts).put("used", h.used).put("last", h.last))
        }
    }.toString()

    fun read(text: String): List<PrintHabit> = try {
        val all = JSONArray(text.ifBlank { "[]" })
        (0 until all.length()).map { i ->
            val h = all.getJSONObject(i)
            val parts = h.getJSONArray("parts")
            PrintHabit(
                h.getString("kind"), (0 until parts.length()).map { parts.getJSONObject(it) }.map { PrintPart(it.getInt("copies"), if (it.getBoolean("color")) ColorMode.COLOR else ColorMode.MONO, it.optString("pages"), it.optString("mono")) }, h.getInt("used"), h.getLong("last"),
            )
        }
    } catch (_: JSONException) {
        // Suggestions are a comfort. Without the old ones the app simply learns again.
        emptyList()
    }
}
