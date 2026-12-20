package app.recitationreader.io

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Remembers the reading position in each document and the bookmarks, in the app's private storage. */
class Library(ctx: Context) {
    class Bookmark(val word: Int, val label: String)

    private val prefs = ctx.getSharedPreferences("recitation", Context.MODE_PRIVATE)

    fun lastWord(docKey: String): Int = prefs.getInt("pos_$docKey", 0)

    fun saveLastWord(docKey: String, word: Int) {
        prefs.edit().putInt("pos_$docKey", word).apply()
    }

    fun bookmarks(docKey: String): List<Bookmark> {
        val raw = prefs.getString("bm_$docKey", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Bookmark(o.getInt("word"), o.getString("label"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun addBookmark(docKey: String, b: Bookmark) {
        val list = bookmarks(docKey).filter { it.word != b.word } + b
        save(docKey, list.sortedBy { it.word })
    }

    fun clearBookmarks(docKey: String) {
        prefs.edit().remove("bm_$docKey").apply()
    }

    private fun save(docKey: String, list: List<Bookmark>) {
        val arr = JSONArray()
        for (b in list) arr.put(JSONObject().put("word", b.word).put("label", b.label))
        prefs.edit().putString("bm_$docKey", arr.toString()).apply()
    }

    fun getBool(key: String, def: Boolean): Boolean = prefs.getBoolean(key, def)
    fun putBool(key: String, v: Boolean) = prefs.edit().putBoolean(key, v).apply()
    fun getInt(key: String, def: Int): Int = prefs.getInt(key, def)
    fun putInt(key: String, v: Int) = prefs.edit().putInt(key, v).apply()
}
