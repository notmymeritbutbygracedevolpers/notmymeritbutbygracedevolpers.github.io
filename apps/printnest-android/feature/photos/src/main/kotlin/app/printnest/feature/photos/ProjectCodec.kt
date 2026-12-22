package app.printnest.feature.photos

import app.printnest.core.model.Arrange
import app.printnest.core.model.CropBox
import app.printnest.core.model.PagePhoto
import app.printnest.core.model.PageWords
import app.printnest.core.model.Papers
import app.printnest.core.model.PhotoEdit
import app.printnest.core.model.PhotoFilter
import app.printnest.core.model.PhotoLook
import app.printnest.core.model.PhotoProject
import app.printnest.core.model.PhotoSetup
import app.printnest.core.model.Place
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Keeps a photo page on the phone while it is worked on, so nothing is lost when Android closes the app in the background. */
internal object ProjectCodec {
    fun write(p: PhotoProject): String {
        val s = p.setup
        val setup = JSONObject().put("paper", s.paper.id).putOpt("sideways", s.landscape).put("margin", s.marginMm).put("gap", s.gapMm).put("arrange", s.arrange.name).put("perPage", s.perPage).put("variant", s.variant)
            .put("fill", s.fillBoxes).put("turn", s.turnToFit).put("w", s.sizeMm.first).put("h", s.sizeMm.second).put("cut", s.cutLines).put("corner", s.cornerMm)
            .put("border", s.borderMm).put("borderColor", s.borderColor).put("background", s.background)
        val photos = JSONArray(p.photos.map { JSONObject().put("id", it.id).put("source", it.source).put("edit", edit(it.edit)).putOpt("place", it.place?.let(::place)) })
        val words = JSONArray(p.words.map { JSONObject().put("id", it.id).put("text", it.text).put("color", it.color).put("bold", it.bold).put("place", place(it.place)) })
        val shapes = JSONObject().also { o -> p.shapes.forEach { (k, v) -> o.put(k.toString(), v) } }
        return JSONObject().put("setup", setup).put("photos", photos).put("words", words).put("shapes", shapes).put("pages", p.handPages).toString()
    }

    /** Null when the text is damaged. The user then starts with an empty page. */
    fun read(text: String): PhotoProject? = try {
        val o = JSONObject(text)
        val s = o.getJSONObject("setup")
        val shapes = o.getJSONObject("shapes")
        PhotoProject(
            PhotoSetup(
                Papers.byId(s.getString("paper")) ?: Papers.A4, if (s.has("sideways")) s.getBoolean("sideways") else null, s.float("margin"), s.float("gap"), Arrange.valueOf(s.getString("arrange")), s.getInt("perPage"),
                s.optInt("variant"), s.getBoolean("fill"), s.getBoolean("turn"), s.float("w") to s.float("h"), s.getBoolean("cut"), s.float("corner"), s.float("border"), s.getInt("borderColor"), s.getInt("background"),
            ),
            o.getJSONArray("photos").objects().map { PagePhoto(it.getLong("id"), it.getInt("source"), edit(it.getJSONObject("edit")), it.optJSONObject("place")?.let(::place)) },
            o.getJSONArray("words").objects().map { PageWords(it.getLong("id"), it.getString("text"), it.getInt("color"), it.getBoolean("bold"), place(it.getJSONObject("place"))) },
            shapes.keys().asSequence().associate { it.toInt() to shapes.float(it) }, o.getInt("pages"),
        )
    } catch (_: JSONException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun edit(e: PhotoEdit) = JSONObject().put("turns", e.turns).put("flip", e.flipped).put("tilt", e.tilt).put("crop", JSONArray(listOf(e.crop.left, e.crop.top, e.crop.right, e.crop.bottom)))
        .put("look", JSONArray(listOf(e.look.brightness, e.look.contrast, e.look.saturation, e.look.warmth))).put("filter", e.look.filter.name)

    private fun edit(o: JSONObject): PhotoEdit {
        val c = o.getJSONArray("crop").floats()
        val l = o.getJSONArray("look").floats()
        return PhotoEdit(o.getInt("turns"), o.getBoolean("flip"), o.float("tilt"), CropBox(c[0], c[1], c[2], c[3]), PhotoLook(l[0], l[1], l[2], l[3], PhotoFilter.valueOf(o.getString("filter"))))
    }

    private fun place(p: Place) = JSONObject().put("page", p.page).put("x", p.x).put("y", p.y).put("w", p.width).put("h", p.height).put("angle", p.angle)
    private fun place(o: JSONObject) = Place(o.getInt("page"), o.float("x"), o.float("y"), o.float("w"), o.float("h"), o.float("angle"))
    private fun JSONObject.float(key: String): Float = getDouble(key).toFloat()
    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray.floats(): List<Float> = (0 until length()).map { getDouble(it).toFloat() }
}
