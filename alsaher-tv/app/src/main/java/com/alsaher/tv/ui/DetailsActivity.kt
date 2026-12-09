package com.alsaher.tv.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.text.HtmlCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.alsaher.tv.R
import com.alsaher.tv.data.ArchiveOrg
import com.alsaher.tv.data.Episode
import com.alsaher.tv.data.Kind
import com.alsaher.tv.data.LibraryStore
import com.alsaher.tv.data.MediaItem
import com.alsaher.tv.data.Playable
import com.alsaher.tv.data.PlayerQueue
import com.alsaher.tv.data.Prefs
import com.bumptech.glide.Glide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** صفحة تفاصيل الفيلم أو المسلسل مع قائمة الحلقات. */
class DetailsActivity : FragmentActivity() {

    companion object {
        private const val EXTRA_ID = "item_id"

        fun start(context: Context, id: String) {
            context.startActivity(Intent(context, DetailsActivity::class.java).putExtra(EXTRA_ID, id))
        }
    }

    private lateinit var backdrop: ImageView
    private lateinit var poster: ImageView
    private lateinit var titleView: TextView
    private lateinit var metaView: TextView
    private lateinit var descriptionView: TextView
    private lateinit var playButton: Button
    private lateinit var favButton: Button
    private lateinit var progress: ProgressBar
    private lateinit var statusView: TextView
    private lateinit var episodesList: RecyclerView
    private val episodeAdapter = EpisodeAdapter { index -> play(index) }

    private var item: MediaItem? = null
    private var episodes: List<Episode> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_details)

        backdrop = findViewById(R.id.backdrop)
        poster = findViewById(R.id.poster)
        titleView = findViewById(R.id.title)
        metaView = findViewById(R.id.meta)
        descriptionView = findViewById(R.id.description)
        playButton = findViewById(R.id.play)
        favButton = findViewById(R.id.fav)
        progress = findViewById(R.id.progress)
        statusView = findViewById(R.id.status)
        episodesList = findViewById(R.id.episodes)

        episodesList.layoutManager = LinearLayoutManager(this)
        episodesList.adapter = episodeAdapter
        playButton.isEnabled = false
        playButton.setOnClickListener { play(0) }
        favButton.setOnClickListener { toggleFavorite() }

        val id = intent.getStringExtra(EXTRA_ID)
        if (id == null) {
            finish()
            return
        }
        lifecycleScope.launch {
            LibraryStore.ensure(applicationContext)
            val found = LibraryStore.find(id)
            if (found == null) {
                Toast.makeText(this@DetailsActivity, R.string.not_found, Toast.LENGTH_LONG).show()
                finish()
                return@launch
            }
            item = found
            bind(found)
        }
    }

    private fun bind(m: MediaItem) {
        titleView.text = m.title
        val typeLabel = getString(if (m.kind == Kind.SERIES) R.string.kind_series else R.string.kind_movie)
        metaView.text = listOfNotNull(typeLabel, m.year, m.group.ifBlank { null }).joinToString("  •  ")
        val description = HtmlCompat.fromHtml(m.description, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim()
        descriptionView.text = description
        descriptionView.visibility = if (description.isEmpty()) View.GONE else View.VISIBLE
        updateFavButton()

        if (!m.poster.isNullOrBlank()) {
            Glide.with(this).load(m.poster).placeholder(R.drawable.card_placeholder).into(poster)
        }
        val back = m.backdrop ?: m.poster
        if (!back.isNullOrBlank()) Glide.with(this).load(back).into(backdrop)

        playButton.setText(if (m.kind == Kind.SERIES) R.string.play_first else R.string.play)
        playButton.requestFocus()

        val directUrl: String? = m.streamUrl
        val archiveId: String? = m.archiveId
        when {
            m.episodes.isNotEmpty() -> showEpisodes(m.episodes)
            directUrl != null && directUrl.isNotBlank() ->
                showEpisodes(listOf(Episode(m.title, directUrl, headers = m.headers)))
            archiveId != null && archiveId.isNotBlank() -> loadArchive(archiveId)
            else -> showStatus(getString(R.string.no_videos), loading = false)
        }
    }

    private fun loadArchive(archiveId: String) {
        showStatus(getString(R.string.loading_episodes), loading = true)
        lifecycleScope.launch {
            val result = try {
                withContext(Dispatchers.IO) { ArchiveOrg.resolveVideos(archiveId) }
            } catch (e: Exception) {
                null
            }
            when {
                result == null -> showStatus(getString(R.string.load_failed), loading = false)
                result.isEmpty() -> showStatus(getString(R.string.no_videos), loading = false)
                else -> showEpisodes(result)
            }
        }
    }

    private fun showEpisodes(list: List<Episode>) {
        episodes = list
        progress.visibility = View.GONE
        playButton.isEnabled = true
        val m = item
        if (list.size > 1) {
            statusView.visibility = View.VISIBLE
            statusView.text = if (m?.kind == Kind.SERIES) {
                getString(R.string.episodes_count, list.size)
            } else {
                getString(R.string.parts_count, list.size)
            }
            episodeAdapter.items = list
            episodesList.visibility = View.VISIBLE
        } else {
            statusView.visibility = View.GONE
            episodesList.visibility = View.GONE
        }
        if (!playButton.hasFocus() && !episodesList.hasFocus()) playButton.requestFocus()
    }

    private fun showStatus(text: String, loading: Boolean) {
        progress.visibility = if (loading) View.VISIBLE else View.GONE
        statusView.visibility = View.VISIBLE
        statusView.text = text
        if (!loading) {
            playButton.isEnabled = false
            favButton.requestFocus()
        }
    }

    private fun play(index: Int) {
        val m = item ?: return
        if (episodes.isEmpty() || index !in episodes.indices) return
        val queue = episodes.map { ep ->
            val title = if (episodes.size > 1) "${m.title} - ${ep.title}" else m.title
            Playable(title, ep.url, ep.headers.ifEmpty { m.headers })
        }
        PlayerQueue.set(queue, index, live = false)
        startActivity(Intent(this, PlayerActivity::class.java))
    }

    private fun toggleFavorite() {
        val m = item ?: return
        Prefs.toggleFavorite(this, m.id)
        updateFavButton()
    }

    private fun updateFavButton() {
        val m = item ?: return
        favButton.setText(if (Prefs.isFavorite(this, m.id)) R.string.fav_remove else R.string.fav_add)
    }
}

class EpisodeAdapter(private val onClick: (Int) -> Unit) : RecyclerView.Adapter<EpisodeAdapter.Holder>() {

    var items: List<Episode> = emptyList()
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    class Holder(val text: TextView) : RecyclerView.ViewHolder(text)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_episode, parent, false) as TextView
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.text.text = "${position + 1}.  ${items[position].title}"
        holder.text.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onClick(pos)
        }
    }

    override fun getItemCount(): Int = items.size
}
