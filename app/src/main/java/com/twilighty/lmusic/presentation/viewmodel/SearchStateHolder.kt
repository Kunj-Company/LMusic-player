package com.twilighty.lmusic.presentation.viewmodel

import com.twilighty.lmusic.data.model.SearchFilterType
import com.twilighty.lmusic.data.model.SearchHistoryItem
import com.twilighty.lmusic.data.model.SearchResultItem
import com.twilighty.lmusic.data.repository.MusicRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.twilighty.lmusic.data.model.LibrarySourceFilter
import com.twilighty.lmusic.data.model.StorageFilter
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.FlowPreview

/**
 * Manages search state and operations.
 * Extracted from PlayerViewModel to improve modularity.
 *
 * Responsibilities:
 * - Search query execution
 * - Search filter management
 * - Search history CRUD operations
 */
@Singleton
class SearchStateHolder @Inject constructor(
    private val musicRepository: MusicRepository,
) {
    private companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
        const val HISTORY_LIMIT = 15
    }

    private data class SearchRequest(
        val query: String,
        val requestId: Long,
    )

    /** Album/artist ids that pass [filter]; null sets mean "not loaded yet" (no filtering). */
    private data class AllowedIds(
        val filter: StorageFilter,
        val albumIds: Set<Long>?,
        val artistIds: Set<Long>?,
    )

    // Search State
    private val _searchResults = MutableStateFlow<ImmutableList<SearchResultItem>>(persistentListOf())
    val searchResults = _searchResults.asStateFlow()

    private val _selectedSearchFilter = MutableStateFlow(SearchFilterType.ALL)
    val selectedSearchFilter = _selectedSearchFilter.asStateFlow()

    private val _searchHistory = MutableStateFlow<ImmutableList<SearchHistoryItem>>(persistentListOf())
    val searchHistory = _searchHistory.asStateFlow()

    /** True from a non-blank query until its first results arrive, so the UI never flashes "No results". */
    private val _isSearching = MutableStateFlow(false)
    val isSearching = _isSearching.asStateFlow()

    /**
     * Search's own Phone / Cloud / Downloaded filter. It is separate from the Library's source filter,
     * so changing it on the Search screen never changes what Library shows.
     */
    private val _localSourceFilter = MutableStateFlow(StorageFilter.ALL)
    val localSourceFilter = _localSourceFilter.asStateFlow()

    private var allowedIds: StateFlow<AllowedIds> = MutableStateFlow(AllowedIds(StorageFilter.ALL, null, null))

    private val searchRequests = MutableSharedFlow<SearchRequest>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val latestSearchRequestId = AtomicLong(0L)

    private var scope: CoroutineScope? = null
    private var searchJob: Job? = null

    /**
     * Initialize with ViewModel scope.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun initialize(scope: CoroutineScope) {
        this.scope = scope
        allowedIds = _localSourceFilter
            .flatMapLatest { filter ->
                if (filter == StorageFilter.ALL) {
                    flowOf(AllowedIds(filter, null, null))
                } else {
                    combine(
                        musicRepository.getAlbums(filter).map { albums -> albums.mapTo(HashSet()) { it.id } },
                        musicRepository.getArtists(filter).map { artists -> artists.mapTo(HashSet()) { it.id } }
                    ) { albumIds, artistIds -> AllowedIds(filter, albumIds, artistIds) }
                }
            }
            .stateIn(scope, SharingStarted.Eagerly, AllowedIds(StorageFilter.ALL, null, null))
        observeSearchRequests()
    }

    fun setLocalSourceFilter(filter: StorageFilter) {
        _localSourceFilter.value = filter
    }

    @OptIn(FlowPreview::class)
    private fun observeSearchRequests() {
        searchJob?.cancel()
        searchJob = scope?.launch {
            searchRequests
                .debounce(SEARCH_DEBOUNCE_MS)
                .collectLatest { request ->
                    val normalizedQuery = request.query

                    if (normalizedQuery.isBlank()) {
                        if (_searchResults.value.isNotEmpty()) {
                            _searchResults.value = persistentListOf()
                        }
                        _isSearching.value = false
                        return@collectLatest
                    }

                    try {
                        val currentFilter = _selectedSearchFilter.value
                        // Search has its own source filter (see [localSourceFilter]). Album/artist id
                        // sets built for another filter are ignored until they catch up.
                        combine(
                            musicRepository.searchAll(normalizedQuery, currentFilter),
                            _localSourceFilter,
                            allowedIds
                        ) { rawResults, sourceFilter, ids ->
                            val current = ids.takeIf { it.filter == sourceFilter }
                            LibrarySourceFilter.filterSearchResults(
                                filter = sourceFilter,
                                results = rawResults,
                                allowedAlbumIds = current?.albumIds,
                                allowedArtistIds = current?.artistIds
                            )
                        }.collect { resultsList ->
                            // Grouped by kind; the screen picks the top result and section order.
                            val sortedResults = resultsList.sortedWith(
                                compareBy { result ->
                                    when (result) {
                                        is SearchResultItem.SongItem -> 0
                                        is SearchResultItem.AlbumItem -> 1
                                        is SearchResultItem.ArtistItem -> 2
                                        is SearchResultItem.PlaylistItem -> 3
                                    }
                                }
                            )

                            if (request.requestId != latestSearchRequestId.get()) {
                                return@collect
                            }

                            val immutableResults = sortedResults.toImmutableList()
                            if (_searchResults.value != immutableResults) {
                                _searchResults.value = immutableResults
                            }
                            _isSearching.value = false
                        }
                    } catch (_: CancellationException) {
                        // Superseded by a newer query; ignore.
                    } catch (e: Exception) {
                        if (request.requestId == latestSearchRequestId.get()) {
                            Timber.e(e, "Error performing search for query: $normalizedQuery")
                            _searchResults.value = persistentListOf()
                            _isSearching.value = false
                        }
                    }
                }
        }
    }

    fun updateSearchFilter(filterType: SearchFilterType) {
        _selectedSearchFilter.value = filterType
    }

    fun loadSearchHistory(limit: Int = HISTORY_LIMIT) {
        scope?.launch {
            try {
                val history = withContext(Dispatchers.IO) {
                    musicRepository.getRecentSearchHistory(limit)
                }
                _searchHistory.value = history.toImmutableList()
            } catch (e: Exception) {
                Timber.e(e, "Error loading search history")
            }
        }
    }

    fun onSearchQuerySubmitted(query: String) {
        scope?.launch {
            if (query.isNotBlank()) {
                try {
                    withContext(Dispatchers.IO) {
                        musicRepository.addSearchHistoryItem(query)
                    }
                    loadSearchHistory()
                } catch (e: Exception) {
                    Timber.e(e, "Error adding search history item")
                }
            }
        }
    }

    fun performSearch(query: String) {
        val normalizedQuery = query.trim()

        val requestId = latestSearchRequestId.incrementAndGet()

        if (normalizedQuery.isBlank()) {
            if (_searchResults.value.isNotEmpty()) {
                _searchResults.value = persistentListOf()
            }
            _isSearching.value = false
        } else {
            _isSearching.value = true
        }

        searchRequests.tryEmit(SearchRequest(normalizedQuery, requestId))
    }

    fun deleteSearchHistoryItem(query: String) {
        scope?.launch {
            try {
                withContext(Dispatchers.IO) {
                    musicRepository.deleteSearchHistoryItemByQuery(query)
                }
                loadSearchHistory()
            } catch (e: Exception) {
                Timber.e(e, "Error deleting search history item")
            }
        }
    }

    fun clearSearchHistory() {
        scope?.launch {
            try {
                withContext(Dispatchers.IO) {
                    musicRepository.clearSearchHistory()
                }
                _searchHistory.value = persistentListOf()
            } catch (e: Exception) {
                Timber.e(e, "Error clearing search history")
            }
        }
    }

    fun onCleared() {
        searchJob?.cancel()
        scope = null
    }
}
