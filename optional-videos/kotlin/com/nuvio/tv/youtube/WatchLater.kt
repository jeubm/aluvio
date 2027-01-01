package com.nuvio.tv.youtube

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** "Watch later" and "saved" per profile, in the phone's format, so its backup carries over. */
internal object WatchLater {
    data class Video(val list: String, val id: String, val title: String, val channel: String)

    private fun prefs(context: Context) = context.getSharedPreferences("aluvio_saved", Context.MODE_PRIVATE)

    fun read(context: Context, profile: Int): List<Video> = runCatching {
        val array = JSONArray(prefs(context).getString("p$profile", "[]"))
        List(array.length()) {
            val item = array.getJSONObject(it)
            Video(item.getString("list"), item.getString("id"), item.getString("title"), item.optString("channel"))
        }
    }.getOrDefault(emptyList())

    /** [list] is "later" or "saved", as on the phone; a video can be in both. */
    fun add(context: Context, profile: Int, id: String, title: String, channel: String, list: String = "later") =
        write(context, profile, listOf(Video(list, id, title, channel)) + read(context, profile).filterNot { it.id == id && it.list == list })

    fun remove(context: Context, profile: Int, id: String, list: String = "later") =
        write(context, profile, read(context, profile).filterNot { it.id == id && it.list == list })

    private fun write(context: Context, profile: Int, videos: List<Video>) {
        val array = JSONArray()
        videos.forEach {
            array.put(JSONObject().put("list", it.list).put("id", it.id).put("title", it.title).put("channel", it.channel))
        }
        prefs(context).edit().putString("p$profile", array.toString()).apply()
    }
}
