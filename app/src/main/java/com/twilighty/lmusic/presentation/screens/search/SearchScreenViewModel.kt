package com.twilighty.lmusic.presentation.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twilighty.lmusic.data.model.StorageFilter
import com.twilighty.lmusic.data.repository.GenreArtwork
import com.twilighty.lmusic.data.repository.MusicRepository
import com.twilighty.lmusic.presentation.viewmodel.SearchStateHolder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Search-screen state that PlayerViewModel doesn't pass through: whether a library search is
 * running, Search's own Phone / Cloud / Downloaded filter, and the genre tiles' covers.
 * [SearchStateHolder] is a singleton, so this is the same holder PlayerViewModel searches with.
 */
@HiltViewModel
class SearchScreenViewModel @Inject constructor(
    private val searchStateHolder: SearchStateHolder,
    musicRepository: MusicRepository,
) : ViewModel() {
    val isSearching: StateFlow<Boolean> = searchStateHolder.isSearching
    val localSourceFilter: StateFlow<StorageFilter> = searchStateHolder.localSourceFilter

    /** Song count and up to four local covers per genre id: one query, kept while Search is on screen. */
    val genreArtwork: StateFlow<Map<String, GenreArtwork>> = musicRepository.getGenreArtwork()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun setLocalSourceFilter(filter: StorageFilter) = searchStateHolder.setLocalSourceFilter(filter)
}
