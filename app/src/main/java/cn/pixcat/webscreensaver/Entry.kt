package cn.pixcat.webscreensaver

import org.json.JSONObject
import org.json.JSONException

enum class EntryType { WEB, IMAGE, VIDEO }
enum class ImageMode { SINGLE, SLIDESHOW }
enum class ImageScale { FIT, FILL }
enum class VideoMode { LOOP, SLIDESHOW }

data class Entry(
    val id: String,
    val name: String,
    val url: String,
    val type: EntryType = EntryType.WEB,
    val imageMode: ImageMode = ImageMode.SINGLE,
    val imageIntervalSec: Int = 10,
    val imageScale: ImageScale = ImageScale.FIT,
    val videoMode: VideoMode = VideoMode.LOOP,
    val videoIntervalSec: Int = 5,
    val videoMuted: Boolean = false
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("name", name)
        o.put("url", url)
        o.put("type", type.name)
        o.put("imageMode", imageMode.name)
        o.put("imageIntervalSec", imageIntervalSec)
        o.put("imageScale", imageScale.name)
        o.put("videoMode", videoMode.name)
        o.put("videoIntervalSec", videoIntervalSec)
        o.put("videoMuted", videoMuted)
        return o
    }

    companion object {
        private fun requiredString(o: JSONObject, key: String): String =
            o.get(key) as? String ?: throw JSONException("Expected string for $key")

        fun fromJson(o: JSONObject): Entry {
            val type = try {
                EntryType.valueOf(o.optString("type", "WEB"))
            } catch (e: IllegalArgumentException) {
                EntryType.WEB
            }
            val imageMode = try {
                ImageMode.valueOf(o.optString("imageMode", "SINGLE"))
            } catch (e: IllegalArgumentException) {
                ImageMode.SINGLE
            }
            val imageScale = try {
                ImageScale.valueOf(o.optString("imageScale", "FIT"))
            } catch (e: IllegalArgumentException) {
                ImageScale.FIT
            }
            val videoMode = try {
                VideoMode.valueOf(o.optString("videoMode", "LOOP"))
            } catch (e: IllegalArgumentException) {
                VideoMode.LOOP
            }
            return Entry(
                id = requiredString(o, "id"),
                name = requiredString(o, "name"),
                url = requiredString(o, "url"),
                type = type,
                imageMode = imageMode,
                imageIntervalSec = o.optInt("imageIntervalSec", 10),
                imageScale = imageScale,
                videoMode = videoMode,
                videoIntervalSec = o.optInt("videoIntervalSec", 5),
                videoMuted = o.optBoolean("videoMuted", false)
            )
        }
    }
}
