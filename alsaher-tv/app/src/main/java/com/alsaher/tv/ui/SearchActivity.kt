package com.alsaher.tv.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.fragment.app.FragmentActivity
import androidx.leanback.app.SearchSupportFragment
import androidx.leanback.widget.ArrayObjectAdapter
import androidx.leanback.widget.HeaderItem
import androidx.leanback.widget.ListRow
import androidx.leanback.widget.ListRowPresenter
import androidx.leanback.widget.ObjectAdapter
import androidx.leanback.widget.OnItemViewClickedListener
import androidx.leanback.widget.Presenter
import androidx.leanback.widget.Row
import androidx.leanback.widget.RowPresenter
import androidx.lifecycle.lifecycleScope
import com.alsaher.tv.R
import com.alsaher.tv.data.LibraryStore
import com.alsaher.tv.data.MediaItem
import kotlinx.coroutines.launch

class SearchActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.search_frame, AlsaherSearchFragment())
                .commit()
        }
    }
}

class AlsaherSearchFragment : SearchSupportFragment(), SearchSupportFragment.SearchResultProvider {

    private val results = ArrayObjectAdapter(ListRowPresenter())
    private val handler = Handler(Looper.getMainLooper())
    private var pendingQuery = ""
    private val searchRunnable = Runnable { runSearch(pendingQuery) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setTitle(getString(R.string.search_hint))
        setSearchResultProvider(this)
        setOnItemViewClickedListener(object : OnItemViewClickedListener {
            override fun onItemClicked(
                itemViewHolder: Presenter.ViewHolder?,
                item: Any?,
                rowViewHolder: RowPresenter.ViewHolder?,
                row: Row?
            ) {
                val media = item as? MediaItem ?: return
                Navigator.open(requireActivity(), media, row)
            }
        })
        val appCtx = requireContext().applicationContext
        lifecycleScope.launch { LibraryStore.ensure(appCtx) }
    }

    override fun onDestroy() {
        handler.removeCallbacks(searchRunnable)
        super.onDestroy()
    }

    override fun getResultsAdapter(): ObjectAdapter = results

    override fun onQueryTextChange(newQuery: String?): Boolean {
        schedule(newQuery.orEmpty(), 350)
        return true
    }

    override fun onQueryTextSubmit(query: String?): Boolean {
        schedule(query.orEmpty(), 0)
        return true
    }

    private fun schedule(query: String, delayMs: Long) {
        pendingQuery = query
        handler.removeCallbacks(searchRunnable)
        handler.postDelayed(searchRunnable, delayMs)
    }

    private fun runSearch(query: String) {
        results.clear()
        val term = query.trim()
        if (term.length < 2) return
        val lib = LibraryStore.library ?: return
        var id = 0L
        addRow(id++, getString(R.string.search_channels), lib.channels.flatMap { it.items }, term)
        addRow(id++, getString(R.string.search_movies), lib.movies.flatMap { it.items }, term)
        addRow(id, getString(R.string.search_series), lib.series.flatMap { it.items }, term)
    }

    private fun addRow(id: Long, title: String, items: List<MediaItem>, term: String) {
        val matches = items.asSequence()
            .filter { it.title.contains(term, ignoreCase = true) }
            .distinctBy { it.id }
            .take(80)
            .toList()
        if (matches.isEmpty()) return
        val adapter = ArrayObjectAdapter(CardPresenter())
        adapter.addAll(0, matches)
        results.add(ListRow(HeaderItem(id, "$title (${matches.size})"), adapter))
    }
}
