package com.alsaher.tv.ui

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.leanback.app.BrowseSupportFragment
import androidx.leanback.widget.ArrayObjectAdapter
import androidx.leanback.widget.HeaderItem
import androidx.leanback.widget.ListRow
import androidx.leanback.widget.ListRowPresenter
import androidx.leanback.widget.OnItemViewClickedListener
import androidx.leanback.widget.Presenter
import androidx.leanback.widget.Row
import androidx.leanback.widget.RowPresenter
import androidx.lifecycle.lifecycleScope
import com.alsaher.tv.BuildConfig
import com.alsaher.tv.R
import com.alsaher.tv.data.Kind
import com.alsaher.tv.data.Library
import com.alsaher.tv.data.LibraryStore
import com.alsaher.tv.data.MediaItem
import com.alsaher.tv.data.Prefs
import com.alsaher.tv.data.Repository
import com.alsaher.tv.update.AppUpdater
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** الشاشة الرئيسية: صفوف للقنوات والأفلام والمسلسلات مع قائمة جانبية. */
class MainFragment : BrowseSupportFragment() {

    private val rowsAdapter = ArrayObjectAdapter(ListRowPresenter())
    private var renderedSignature: String? = null
    private var renderedFavorites: Set<String> = emptySet()
    private var loadJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ctx = requireContext()

        setTitle(getString(R.string.app_name))
        setBadgeDrawable(ContextCompat.getDrawable(ctx, R.drawable.logo_badge))
        setHeadersState(BrowseSupportFragment.HEADERS_ENABLED)
        setHeadersTransitionOnBackEnabled(true)
        setBrandColor(ContextCompat.getColor(ctx, R.color.brand_dark))
        setSearchAffordanceColor(ContextCompat.getColor(ctx, R.color.accent))
        setAdapter(rowsAdapter)

        setOnSearchClickedListener {
            startActivity(Intent(requireContext(), SearchActivity::class.java))
        }

        setOnItemViewClickedListener(object : OnItemViewClickedListener {
            override fun onItemClicked(
                itemViewHolder: Presenter.ViewHolder?,
                item: Any?,
                rowViewHolder: RowPresenter.ViewHolder?,
                row: Row?
            ) {
                val media = item as? MediaItem ?: return
                if (media.kind == Kind.ACTION) handleAction(media.id)
                else Navigator.open(requireActivity(), media, row)
            }
        })

        loadLibrary(forceRefresh = false)
    }

    override fun onResume() {
        super.onResume()
        // تحديث صف المفضلة عند الرجوع من صفحة التفاصيل
        val lib = LibraryStore.library ?: return
        if (Prefs.favorites(requireContext()) != renderedFavorites) render(lib, force = true)
    }

    private fun loadLibrary(forceRefresh: Boolean) {
        loadJob?.cancel()
        val appCtx = requireContext().applicationContext
        loadJob = lifecycleScope.launch {
            // 1) عرض فوري من النسخة المحفوظة/المضمّنة
            if (!forceRefresh) {
                val offline = try {
                    Repository.load(appCtx, online = false)
                } catch (e: Exception) {
                    Library.EMPTY
                }
                LibraryStore.set(offline)
                render(offline, force = false)
            }

            // 2) تحديث من الإنترنت في الخلفية
            setTitle(getString(R.string.updating))
            val online = try {
                Repository.load(appCtx, online = true)
            } catch (e: Exception) {
                null
            }
            setTitle(getString(R.string.app_name))

            if (online != null && !online.isEmpty()) {
                LibraryStore.set(online)
                render(online, force = forceRefresh)
                if (forceRefresh) toast(R.string.content_updated)
            } else if (forceRefresh || LibraryStore.library?.isEmpty() != false) {
                toast(if (LibraryStore.library?.isEmpty() != false) R.string.no_content else R.string.content_update_failed)
            }

            // 3) فحص تحديث التطبيق نفسه
            activity?.let { AppUpdater.check(it, manual = false) }
        }
    }

    private fun render(lib: Library, force: Boolean) {
        val ctx = context ?: return
        val favorites = Prefs.favorites(ctx)
        val signature = lib.signature()
        if (!force && signature == renderedSignature && favorites == renderedFavorites && rowsAdapter.size() > 0) return
        renderedSignature = signature
        renderedFavorites = favorites

        rowsAdapter.clear()
        var headerId = 0L

        val favItems = favorites.mapNotNull { LibraryStore.find(it) }
        if (favItems.isNotEmpty()) addRow(headerId++, getString(R.string.row_favorites), favItems)

        for (s in lib.channels) addRow(headerId++, getString(R.string.prefix_live, s.title), s.items)
        for (s in lib.movies) addRow(headerId++, getString(R.string.prefix_movies, s.title), s.items)
        for (s in lib.series) addRow(headerId++, getString(R.string.prefix_series, s.title), s.items)

        val actions = listOf(
            MediaItem(ACTION_REFRESH, Kind.ACTION, getString(R.string.action_refresh), iconRes = R.drawable.ic_refresh),
            MediaItem(ACTION_SEARCH, Kind.ACTION, getString(R.string.action_search), iconRes = R.drawable.ic_search),
            MediaItem(ACTION_UPDATE, Kind.ACTION, getString(R.string.action_update), iconRes = R.drawable.ic_update),
            MediaItem(ACTION_ABOUT, Kind.ACTION, getString(R.string.action_about), iconRes = R.drawable.ic_info)
        )
        addRow(headerId, getString(R.string.row_settings), actions)
    }

    private fun addRow(id: Long, title: String, items: List<MediaItem>) {
        if (items.isEmpty()) return
        val listAdapter = ArrayObjectAdapter(CardPresenter())
        listAdapter.addAll(0, items)
        rowsAdapter.add(ListRow(HeaderItem(id, title), listAdapter))
    }

    private fun handleAction(id: String) {
        val act = activity ?: return
        when (id) {
            ACTION_REFRESH -> loadLibrary(forceRefresh = true)
            ACTION_SEARCH -> startActivity(Intent(act, SearchActivity::class.java))
            ACTION_UPDATE -> AppUpdater.check(act, manual = true)
            ACTION_ABOUT -> AlertDialog.Builder(act)
                .setTitle(R.string.about_title)
                .setMessage(getString(R.string.about_message, BuildConfig.VERSION_NAME))
                .setPositiveButton(R.string.ok, null)
                .show()
        }
    }

    private fun toast(res: Int) {
        val ctx = context ?: return
        Toast.makeText(ctx, res, Toast.LENGTH_LONG).show()
    }

    companion object {
        private const val ACTION_REFRESH = "action:refresh"
        private const val ACTION_SEARCH = "action:search"
        private const val ACTION_UPDATE = "action:update"
        private const val ACTION_ABOUT = "action:about"
    }
}
