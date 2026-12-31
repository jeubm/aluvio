package com.nuvio.app.features.media

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.mobilemedia.GroupWatch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.sala_remove
import nuvio.composeapp.generated.resources.video_saved_empty
import nuvio.composeapp.generated.resources.video_saved_list
import nuvio.composeapp.generated.resources.video_later_list
import org.jetbrains.compose.resources.stringResource
import org.json.JSONArray
import org.json.JSONObject

private data class SavedVideo(val list: String, val id: String, val title: String, val channel: String)

/** "Saved" and "Watch later" of the YouTube page, kept on this phone for each profile. */
internal object SavedVideos {
    private var version by mutableIntStateOf(0)

    private fun prefs(context: Context) = context.getSharedPreferences("aluvio_saved", Context.MODE_PRIVATE)

    private fun read(context: Context, profile: Int): List<SavedVideo> = runCatching {
        val array = JSONArray(prefs(context).getString("p$profile", "[]"))
        List(array.length()) { index ->
            val item = array.getJSONObject(index)
            SavedVideo(item.getString("list"), item.getString("id"), item.getString("title"), item.optString("channel"))
        }
    }.getOrDefault(emptyList())

    private fun write(context: Context, profile: Int, videos: List<SavedVideo>) {
        val array = JSONArray()
        videos.forEach {
            array.put(JSONObject().put("list", it.list).put("id", it.id).put("title", it.title).put("channel", it.channel))
        }
        prefs(context).edit().putString("p$profile", array.toString()).apply()
        version++
    }

    fun add(context: Context, profile: Int, list: String, id: String, title: String, channel: String) {
        val others = read(context, profile).filterNot { it.list == list && it.id == id }
        write(context, profile, listOf(SavedVideo(list, id, title, channel)) + others)
    }

    fun forget(context: Context, profile: Int) = prefs(context).edit().remove("p$profile").apply()

    @Composable
    fun Page(context: Context, profile: Int) {
        val videos = remember(profile, version) { read(context, profile) }
        if (videos.isEmpty()) {
            Text(stringResource(Res.string.video_saved_empty), Modifier.padding(vertical = 16.dp))
            return
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("later" to Res.string.video_later_list, "saved" to Res.string.video_saved_list).forEach { (list, label) ->
                val own = videos.filter { it.list == list }
                if (own.isEmpty()) return@forEach
                item(key = list) { Text(stringResource(label), style = MaterialTheme.typography.titleMedium) }
                items(own, key = { list + it.id }) { video ->
                    Row(
                        Modifier.fillMaxWidth().clickable { GroupWatch.open.value = video.id },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            "https://i.ytimg.com/vi/${video.id}/mqdefault.jpg",
                            contentDescription = null,
                            modifier = Modifier.width(112.dp).height(63.dp),
                            contentScale = ContentScale.Crop,
                        )
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(video.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(video.channel, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        IconButton(onClick = { write(context, profile, videos - video) }) {
                            Icon(Icons.Rounded.Close, stringResource(Res.string.sala_remove))
                        }
                    }
                }
            }
        }
    }
}
