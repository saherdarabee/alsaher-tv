package com.alsaher.tv.ui

import android.app.Activity
import android.content.Intent
import androidx.leanback.widget.ListRow
import androidx.leanback.widget.Row
import com.alsaher.tv.data.Kind
import com.alsaher.tv.data.MediaItem
import com.alsaher.tv.data.Playable
import com.alsaher.tv.data.PlayerQueue

object Navigator {

    /** يفتح العنصر: القناة تشتغل فوراً، والفيلم/المسلسل يفتح صفحة التفاصيل. */
    fun open(activity: Activity, item: MediaItem, row: Row?) {
        when (item.kind) {
            Kind.CHANNEL -> {
                val siblings = rowItems(row).filter { it.kind == Kind.CHANNEL && !it.streamUrl.isNullOrBlank() }
                    .ifEmpty { listOf(item) }
                val index = siblings.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                playChannels(activity, siblings, index)
            }
            Kind.MOVIE, Kind.SERIES -> DetailsActivity.start(activity, item.id)
            Kind.ACTION -> Unit
        }
    }

    fun playChannels(activity: Activity, channels: List<MediaItem>, index: Int) {
        val queue = channels.mapNotNull { ch ->
            val url = ch.streamUrl ?: return@mapNotNull null
            Playable(ch.title, url, ch.headers)
        }
        if (queue.isEmpty()) return
        PlayerQueue.set(queue, index, live = true)
        activity.startActivity(Intent(activity, PlayerActivity::class.java))
    }

    fun rowItems(row: Row?): List<MediaItem> {
        val adapter = (row as? ListRow)?.adapter ?: return emptyList()
        return (0 until adapter.size()).mapNotNull { adapter.get(it) as? MediaItem }
    }
}
