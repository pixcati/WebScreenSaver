package cn.pixcat.webscreensaver

import android.content.Context
import org.json.JSONArray
import org.json.JSONException

object EntryStore {
    const val PREFS = "websaver"
    const val KEY_ENTRIES = "entries"
    private const val KEY_ACTIVE_DREAM = "active_id"
    const val KEY_ACTIVE_WALLPAPER = "active_wallpaper_id"
    const val DEFAULT_CLOCK_URL = "https://www.pixcat.cn/lab/clock.html"
    const val DANMU_URL = "https://pixcat.cn/lab/dm.html"
    const val ACG_VIDEO_URL = "https://t.alcy.cc/acg"
    const val FJ_IMAGE_URL = "https://t.alcy.cc/fj"
    const val AA1_FJ_VIDEO_URL = "https://v.api.aa1.cn/api/api-fj/index.php?aa1=suf7y58th48u935"
    const val BAD_APPLE_URL = "https://gh-proxy.com/https://raw.githubusercontent.com/bad-apple-lab/Bad-Apple/main/badapple.mp4"

    fun defaultEntries(): MutableList<Entry> = mutableListOf(
        Entry("clock", "我的时钟", DEFAULT_CLOCK_URL, EntryType.WEB),
        Entry("matrix", "黑客帝国", "https://lab.ur1.fun/hacker/", EntryType.WEB),
        Entry(
            "acg", "ACG 动态壁纸", ACG_VIDEO_URL, EntryType.VIDEO,
            videoMode = VideoMode.SLIDESHOW, videoIntervalSec = 2
        ),
        Entry(
            "fj", "随机风景壁纸", FJ_IMAGE_URL, EntryType.IMAGE,
            imageMode = ImageMode.SLIDESHOW, imageIntervalSec = 5
        ),
        Entry(
            "aa1fj", "随机风景视频", AA1_FJ_VIDEO_URL, EntryType.VIDEO,
            videoMode = VideoMode.SLIDESHOW, videoIntervalSec = 2
        ),
        Entry(
            "badapple", "Bad Apple", BAD_APPLE_URL, EntryType.VIDEO,
            videoMode = VideoMode.LOOP
        )
    )

    fun loadEntries(ctx: Context): MutableList<Entry> {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ENTRIES, null)
        if (raw == null) {
            val def = defaultEntries()
            saveEntries(ctx, def)
            return def
        }
        val list = mutableListOf<Entry>()
        val arr = try {
            JSONArray(raw)
        } catch (e: JSONException) {
            // Keep damaged stored data intact for recovery.
            return mutableListOf()
        }
        var malformed = false
        for (i in 0 until arr.length()) {
            try {
                list.add(Entry.fromJson(arr.getJSONObject(i)))
            } catch (e: JSONException) {
                malformed = true
            }
        }
        // Existing migrations write back; never run them on a partial recovery.
        if (malformed) return list
        if (list.size == 1 && list[0].id == "clock" && list[0].name == "专属时钟") {
            val def = defaultEntries()
            saveEntries(ctx, def)
            return def
        }
        var changed = false
        val out = list.mapNotNull { e ->
            if (e.type == EntryType.WEB && e.url == "https://pixcat.cn/lab/clock.html") {
                changed = true
                e.copy(url = DEFAULT_CLOCK_URL)
            } else if (e.url == DANMU_URL) {
                changed = true
                null
            } else if (e.url == FJ_IMAGE_URL && e.name == "风景") {
                changed = true
                e.copy(name = "随机风景壁纸")
            } else e
        }.toMutableList()
        if (out.none { it.url == ACG_VIDEO_URL }) {
            out.add(
                Entry(
                    "acg", "ACG 动态壁纸", ACG_VIDEO_URL, EntryType.VIDEO,
                    videoMode = VideoMode.SLIDESHOW, videoIntervalSec = 2
                )
            )
            changed = true
        }
        if (out.none { it.url == FJ_IMAGE_URL }) {
            out.add(
                Entry(
                    "fj", "风景", FJ_IMAGE_URL, EntryType.IMAGE,
                    imageMode = ImageMode.SLIDESHOW, imageIntervalSec = 5
                )
            )
            changed = true
        }
        if (out.none { it.url == AA1_FJ_VIDEO_URL }) {
            out.add(
                Entry(
                    "aa1fj", "随机风景视频", AA1_FJ_VIDEO_URL, EntryType.VIDEO,
                    videoMode = VideoMode.SLIDESHOW, videoIntervalSec = 2
                )
            )
            changed = true
        }
        if (out.none { it.url == BAD_APPLE_URL }) {
            out.add(
                Entry(
                    "badapple", "Bad Apple", BAD_APPLE_URL, EntryType.VIDEO,
                    videoMode = VideoMode.LOOP
                )
            )
            changed = true
        }
        if (changed) {
            val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val ids = out.map { it.id }.toSet()
            val edit = prefs.edit()
            val dreamId = prefs.getString(KEY_ACTIVE_DREAM, null)
            if (dreamId != null && dreamId !in ids) {
                edit.putString(KEY_ACTIVE_DREAM, out.firstOrNull()?.id)
            }
            val wpId = prefs.getString(KEY_ACTIVE_WALLPAPER, null)
            if (wpId != null && wpId !in ids) {
                edit.putString(KEY_ACTIVE_WALLPAPER, out.firstOrNull()?.id)
            }
            edit.apply()
            saveEntries(ctx, out)
            return out
        }
        return list
    }

    fun saveEntries(ctx: Context, list: List<Entry>) {
        val arr = JSONArray()
        for (e in list) arr.put(e.toJson())
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ENTRIES, arr.toString()).apply()
    }

    fun activeDreamId(ctx: Context): String? {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var id = prefs.getString(KEY_ACTIVE_DREAM, null)
        if (id == null) {
            id = loadEntries(ctx).firstOrNull()?.id
            if (id != null) prefs.edit().putString(KEY_ACTIVE_DREAM, id).apply()
        }
        return id
    }

    fun setActiveDreamId(ctx: Context, id: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ACTIVE_DREAM, id).apply()
    }

    fun activeDreamEntry(ctx: Context): Entry? {
        val id = activeDreamId(ctx) ?: return null
        return loadEntries(ctx).find { it.id == id } ?: loadEntries(ctx).firstOrNull()
    }

    fun activeWallpaperId(ctx: Context): String? {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var id = prefs.getString(KEY_ACTIVE_WALLPAPER, null)
        if (id == null) {
            id = activeDreamId(ctx)
            if (id != null) prefs.edit().putString(KEY_ACTIVE_WALLPAPER, id).apply()
        }
        return id
    }

    fun setActiveWallpaperId(ctx: Context, id: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ACTIVE_WALLPAPER, id).apply()
    }

    fun activeWallpaperEntry(ctx: Context): Entry? {
        val id = activeWallpaperId(ctx) ?: return null
        return loadEntries(ctx).find { it.id == id } ?: loadEntries(ctx).firstOrNull()
    }

    fun newId(): String = "u" + System.currentTimeMillis()
}
