package com.twilighty.lmusic.presentation.streaming

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twilighty.lmusic.data.stream.StreamingCollection
import com.twilighty.lmusic.data.stream.StreamingShelf
import com.twilighty.lmusic.data.stream.StreamingTrack
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class StreamingTab {
    FEED,
    LIBRARY,
    SEARCH,
}

/** An open playlist, album or artist page: a song list, or shelves for an artist. */
data class StreamingPage<T : StreamingTrack, C : StreamingCollection>(
    val title: String,
    val tracks: List<T> = emptyList(),
    val shelves: List<StreamingShelf<T, C>> = emptyList(),
    /** The playlist or album shown, when it can be imported as an LMusic playlist. */
    val source: C? = null,
    /** The playlist, album or artist this page was opened from (cover, subtitle, retry). */
    val origin: C? = null,
)

enum class StreamingStatusKind {
    /** A download or import is running. */
    PROGRESS,
    SUCCESS,
    ERROR,
    INFO,
}

/** A short message about a download, import or sign-out, shown as a toast. */
data class StreamingStatus(val text: String, val kind: StreamingStatusKind)

data class StreamingDashboardState<T : StreamingTrack, C : StreamingCollection>(
    val tab: StreamingTab = StreamingTab.FEED,
    val loading: Boolean = false,
    val error: String? = null,
    val feed: List<StreamingShelf<T, C>> = emptyList(),
    val library: List<StreamingShelf<T, C>> = emptyList(),
    val searchResults: List<StreamingShelf<T, C>> = emptyList(),
    val openPage: StreamingPage<T, C>? = null,
    /** Search suggestions for what is being typed. */
    val suggestions: List<String> = emptyList(),
    val status: StreamingStatus? = null,
    /** How many pages are open (the shown one plus those back returns to). */
    val pageDepth: Int = 0,
    /** The last query searched, null before the first search. */
    val searchedQuery: String? = null,
    /** This session's searches, newest first. */
    val recentSearches: List<String> = emptyList(),
) {
    val canGoBack: Boolean get() = openPage != null
}

/**
 * Feed, library and search of a streaming service, with playlist, album and artist
 * pages that back returns through. Each service supplies the calls; the paging,
 * suggestions, downloads and imports work the same for all of them.
 */
abstract class StreamingDashboardViewModel<T : StreamingTrack, C : StreamingCollection>(
    /** Shown in errors and as the queue name, e.g. "YouTube Music". */
    val serviceName: String,
    private val downloadStatus: StateFlow<String?>,
    private val clearDownloadStatus: () -> Unit,
) : ViewModel() {

    abstract val isLoggedIn: StateFlow<Boolean>
    abstract val accountName: StateFlow<String>

    protected abstract val loggedInNow: Boolean
    protected abstract suspend fun loadFeed(): List<StreamingShelf<T, C>>
    protected abstract suspend fun loadLibrary(): List<StreamingShelf<T, C>>
    protected abstract suspend fun loadSearch(query: String): List<StreamingShelf<T, C>>
    protected abstract suspend fun loadPage(collection: C): StreamingPage<T, C>
    protected abstract suspend fun loadSuggestions(input: String): List<String>
    protected abstract fun signOut()

    /** Remembers the queue; each song is saved to the library when it starts to play. */
    abstract fun prepareQueue(tracks: List<T>, start: T)
    abstract fun download(tracks: List<T>)

    /** Saves [tracks] and makes them an LMusic playlist named [title]; returns how many were added. */
    protected abstract suspend fun importAsPlaylist(collection: C, title: String, tracks: List<T>): Int

    private val _state = MutableStateFlow(StreamingDashboardState<T, C>())
    val state: StateFlow<StreamingDashboardState<T, C>> = combine(_state, downloadStatus) { state, download ->
        state.copy(status = download?.let(::downloadStatusOf) ?: state.status)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StreamingDashboardState())

    /** Pages opened from a list, so back returns to the one before (artist → album → back). */
    private val pageStack = ArrayDeque<StreamingPage<T, C>>()
    private var suggestJob: Job? = null
    /** The running feed, library, search or page load; a newer one replaces it. */
    private var loadJob: Job? = null
    private var statusJob: Job? = null

    init {
        viewModelScope.launch {
            downloadStatus.collect { status ->
                if (status != null && downloadStatusOf(status).kind != StreamingStatusKind.PROGRESS) {
                    delay(3000)
                    clearDownloadStatus()
                }
            }
        }
    }

    /**
     * The downloaders report plain text; this is the one place that maps their messages
     * ("Downloading …", "Saved …", "Download failed: …", "Removed …", "Could not remove …").
     */
    private fun downloadStatusOf(text: String): StreamingStatus = StreamingStatus(
        text = text,
        kind = when {
            text.startsWith("Downloading") -> StreamingStatusKind.PROGRESS
            text.startsWith("Download failed") || text.startsWith("Could not") -> StreamingStatusKind.ERROR
            else -> StreamingStatusKind.SUCCESS
        },
    )

    /** Shows [status]; anything but progress hides itself after a few seconds. */
    private fun showStatus(status: StreamingStatus) {
        statusJob?.cancel()
        _state.update { it.copy(status = status) }
        if (status.kind == StreamingStatusKind.PROGRESS) return
        statusJob = viewModelScope.launch {
            delay(3000)
            _state.update { if (it.status == status) it.copy(status = null) else it }
        }
    }

    /** Hides the toast now. */
    fun dismissStatus() {
        statusJob?.cancel()
        if (state.value.status?.kind != StreamingStatusKind.PROGRESS) clearDownloadStatus()
        _state.update { it.copy(status = null) }
    }

    /** The options sheet can add to playlists and like, which need the song saved first. */
    fun saveForOptions(track: T) {
        prepareQueue(listOf(track), track)
    }

    private fun launchLoad(block: suspend () -> Unit) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch { block() }
    }

    private fun pageDepth(open: StreamingPage<T, C>?): Int = pageStack.size + if (open != null) 1 else 0

    fun loadFeedTab() {
        refresh(StreamingTab.FEED)
    }

    private var seenLoggedIn: Boolean? = null

    /**
     * Called when the screen shows and whenever sign-in changes. Coming back to the
     * screen keeps the tab and what was loaded; signing in or out reloads the feed.
     */
    fun onSession(loggedIn: Boolean) {
        val previous = seenLoggedIn
        seenLoggedIn = loggedIn
        when {
            previous == null -> if (_state.value.feed.isEmpty()) refresh(StreamingTab.FEED)
            previous != loggedIn -> {
                pageStack.clear()
                _state.update { it.copy(library = emptyList(), openPage = null, pageDepth = 0) }
                refresh(StreamingTab.FEED)
            }
        }
    }

    fun reload() {
        val tab = _state.value.tab
        if (tab == StreamingTab.SEARCH) return
        if (tab == StreamingTab.LIBRARY && !loggedInNow) return
        refresh(tab)
    }

    /** Tries what is on screen again: the open page, the last search, or the tab. */
    fun retry() {
        val current = _state.value
        val page = current.openPage
        when {
            page != null -> page.origin?.let(::reloadPage)
            current.tab == StreamingTab.SEARCH -> current.searchedQuery?.let { search(it) }
            else -> reload()
        }
    }

    fun removeRecentSearch(query: String) {
        _state.update { it.copy(recentSearches = it.recentSearches - query) }
    }

    fun clearRecentSearches() {
        _state.update { it.copy(recentSearches = emptyList()) }
    }

    fun selectTab(tab: StreamingTab) {
        pageStack.clear()
        val previous = _state.value
        val stopLoad = previous.loading && (previous.tab != tab || previous.openPage != null)
        if (stopLoad) loadJob?.cancel()
        _state.update {
            it.copy(tab = tab, openPage = null, error = null, loading = it.loading && !stopLoad, pageDepth = 0)
        }
        when (tab) {
            StreamingTab.FEED -> if (_state.value.feed.isEmpty()) refresh(tab)
            StreamingTab.LIBRARY -> if (_state.value.library.isEmpty() && loggedInNow) refresh(tab)
            StreamingTab.SEARCH -> Unit
        }
    }

    fun search(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        launchLoad {
            suggestJob?.cancel()
            pageStack.clear()
            _state.update {
                it.copy(
                    tab = StreamingTab.SEARCH,
                    loading = true,
                    error = null,
                    openPage = null,
                    pageDepth = 0,
                    suggestions = emptyList(),
                    searchedQuery = trimmed,
                    recentSearches = (listOf(trimmed) + it.recentSearches.filterNot { r -> r.equals(trimmed, ignoreCase = true) }).take(8),
                )
            }
            runCatching { loadSearch(trimmed) }
                .onSuccess { shelves -> _state.update { it.copy(loading = false, searchResults = shelves) } }
                .onFailure { error ->
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    _state.update { it.copy(loading = false, error = error.message ?: "Search failed") }
                }
        }
    }

    fun openCollection(collection: C) {
        // Keep the page being left so back can return to it.
        _state.value.openPage?.let(pageStack::addLast)
        reloadPage(collection)
    }

    private fun reloadPage(collection: C) {
        launchLoad {
            val placeholder = StreamingPage<T, C>(title = collection.title, origin = collection)
            _state.update {
                it.copy(loading = true, error = null, openPage = placeholder, pageDepth = pageDepth(placeholder))
            }
            runCatching { loadPage(collection) }
                .onSuccess { page ->
                    val title = page.title.ifBlank { collection.title }
                    _state.update { it.copy(loading = false, openPage = page.copy(title = title, origin = collection)) }
                }
                .onFailure { error ->
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    _state.update { it.copy(loading = false, error = error.message ?: "Could not open ${collection.title}") }
                }
        }
    }

    /** Back from an open page: to the previous page, or to the tab. */
    fun closePage() {
        if (_state.value.loading) loadJob?.cancel()
        val previous = pageStack.removeLastOrNull()
        _state.update { it.copy(openPage = previous, error = null, loading = false, pageDepth = pageDepth(previous)) }
    }

    /** Suggestions while typing in search. */
    fun suggest(input: String) {
        suggestJob?.cancel()
        val trimmed = input.trim()
        if (trimmed.length < 2) {
            _state.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestJob = viewModelScope.launch {
            delay(250)
            val suggestions = runCatching { loadSuggestions(trimmed) }.getOrDefault(emptyList())
            _state.update { it.copy(suggestions = suggestions.take(6)) }
        }
    }

    /** Adds the open playlist or album to LMusic playlists; importing it again refreshes it. */
    fun importOpenPage() {
        val page = _state.value.openPage ?: return
        val collection = page.source ?: return
        if (page.tracks.isEmpty()) return
        viewModelScope.launch {
            showStatus(StreamingStatus("Importing ${page.title}…", StreamingStatusKind.PROGRESS))
            val status = runCatching { importAsPlaylist(collection, page.title, page.tracks.distinctBy { it.key }) }
                .fold(
                    onSuccess = { count -> StreamingStatus("Imported ${page.title} · $count songs", StreamingStatusKind.SUCCESS) },
                    onFailure = { error -> StreamingStatus("Import failed: ${error.message ?: page.title}", StreamingStatusKind.ERROR) },
                )
            showStatus(status)
        }
    }

    /** Signs out and stays on the screen: the feed reloads signed out. */
    fun logout() {
        loadJob?.cancel()
        pageStack.clear()
        signOut()
        _state.value = StreamingDashboardState()
        showStatus(StreamingStatus("Signed out of $serviceName", StreamingStatusKind.INFO))
    }

    private fun refresh(tab: StreamingTab) {
        launchLoad {
            _state.update { it.copy(loading = true, error = null, tab = tab) }
            runCatching { if (tab == StreamingTab.LIBRARY) loadLibrary() else loadFeed() }
                .onSuccess { shelves ->
                    _state.update {
                        if (tab == StreamingTab.LIBRARY) it.copy(loading = false, library = shelves)
                        else it.copy(loading = false, feed = shelves)
                    }
                }
                .onFailure { error ->
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    _state.update { it.copy(loading = false, error = error.message ?: "Could not load $serviceName") }
                }
        }
    }
}
