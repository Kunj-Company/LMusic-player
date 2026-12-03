package com.twilighty.lmusic.presentation.viewmodel

import com.twilighty.lmusic.data.DailyMixManager
import com.twilighty.lmusic.data.model.OfflineSongFilter
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.data.preferences.UserPreferencesRepository
import com.twilighty.lmusic.data.repository.MusicRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages Daily Mix and Your Mix state.
 * Extracted from PlayerViewModel to improve modularity.
 *
 * Responsibilities:
 * - Generate and update daily/your mixes
 * - Persist and restore mix state
 * - Check if mix needs updating based on day change
 */
@Singleton
class DailyMixStateHolder @Inject constructor(
    private val dailyMixManager: DailyMixManager,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val musicRepository: MusicRepository
) {
    private var scope: CoroutineScope? = null
    private var updateJob: Job? = null
    @Volatile
    private var lastFavoriteSongIdsFlow: kotlinx.coroutines.flow.Flow<Set<String>>? = null

    private val _dailyMixSongs = MutableStateFlow<ImmutableList<Song>>(persistentListOf())
    val dailyMixSongs: StateFlow<ImmutableList<Song>> = _dailyMixSongs.asStateFlow()

    private val _yourMixSongs = MutableStateFlow<ImmutableList<Song>>(persistentListOf())
    val yourMixSongs: StateFlow<ImmutableList<Song>> = _yourMixSongs.asStateFlow()

    /**
     * Initialize with coroutine scope from ViewModel.
     */
    fun initialize(coroutineScope: CoroutineScope) {
        scope = coroutineScope
    }

    /**
     * Remove a song from the daily mix.
     */
    fun removeFromDailyMix(songId: String) {
        _dailyMixSongs.update { currentList ->
            currentList.filterNot { it.id == songId }.toImmutableList()
        }
    }

    /**
     * Update the daily mix with new songs.
     * Uses getAllSongsOnce() to load songs on-demand instead of keeping a permanent subscription.
     */
    fun updateDailyMix(favoriteSongIdsFlow: kotlinx.coroutines.flow.Flow<Set<String>>) {
        lastFavoriteSongIdsFlow = favoriteSongIdsFlow
        updateJob?.cancel()
        updateJob = scope?.launch(Dispatchers.IO) {
            // Mixes use only music on the phone (added files and downloads), never streams.
            val allSongs = musicRepository.getAllSongsOnce()
            val localSongs = OfflineSongFilter.filter(allSongs)
            if (localSongs.isNotEmpty()) {
                val favoriteIds = favoriteSongIdsFlow.first()

                // Generate daily mix
                val mix = OfflineSongFilter.filter(dailyMixManager.generateDailyMix(localSongs, favoriteIds))
                _dailyMixSongs.value = mix.toImmutableList()
                userPreferencesRepository.saveDailyMixSongIds(mix.map { it.id })

                // Generate your mix
                val yourMix = OfflineSongFilter.filter(dailyMixManager.generateYourMix(localSongs, favoriteIds))
                _yourMixSongs.value = yourMix.toImmutableList()
                userPreferencesRepository.saveYourMixSongIds(yourMix.map { it.id })
            } else if (allSongs.isNotEmpty()) {
                // Only cloud songs in the library: show no mix rather than one made of streams.
                _dailyMixSongs.value = persistentListOf()
                _yourMixSongs.value = persistentListOf()
                userPreferencesRepository.saveDailyMixSongIds(emptyList())
                userPreferencesRepository.saveYourMixSongIds(emptyList())
            } else {
                _yourMixSongs.value = persistentListOf()
            }
        }
    }

    /**
     * Load persisted daily mix from storage using direct DB queries by IDs
     * instead of combining with the full allSongs flow.
     */
    fun loadPersistedDailyMix() {
        // Load Daily Mix
        scope?.launch {
            val dailyMixIds = userPreferencesRepository.dailyMixSongIdsFlow.first()
            if (dailyMixIds.isNotEmpty() && _dailyMixSongs.value.isEmpty()) {
                val songs = withContext(Dispatchers.IO) {
                    musicRepository.getSongsByIds(dailyMixIds).first()
                }
                if (songs.isNotEmpty()) {
                    // Maintain persisted order
                    val songMap = songs.associateBy { it.id }
                    val orderedSongs = dailyMixIds.mapNotNull { songMap[it] }
                    val localSongs = OfflineSongFilter.filter(orderedSongs)
                    _dailyMixSongs.value = localSongs.toImmutableList()
                    if (localSongs.size != orderedSongs.size) {
                        dropCloudSongsFromPersistedMix { saveDailyMixSongIds(localSongs.map { it.id }) }
                    }
                }
            }
        }

        // Load Your Mix
        scope?.launch {
            val yourMixIds = userPreferencesRepository.yourMixSongIdsFlow.first()
            if (yourMixIds.isNotEmpty() && _yourMixSongs.value.isEmpty()) {
                val songs = withContext(Dispatchers.IO) {
                    musicRepository.getSongsByIds(yourMixIds).first()
                }
                if (songs.isNotEmpty()) {
                    val songMap = songs.associateBy { it.id }
                    val orderedSongs = yourMixIds.mapNotNull { songMap[it] }
                    val localSongs = OfflineSongFilter.filter(orderedSongs)
                    _yourMixSongs.value = localSongs.toImmutableList()
                    if (localSongs.size != orderedSongs.size) {
                        dropCloudSongsFromPersistedMix { saveYourMixSongIds(localSongs.map { it.id }) }
                    }
                }
            }
        }
    }

    /**
     * A mix saved by an older version held cloud songs: save it without them and clear the last
     * update time so the next [checkAndUpdateIfNeeded] builds a fresh local-only mix. When the
     * favourites flow is already known, rebuild right away.
     */
    private suspend fun dropCloudSongsFromPersistedMix(
        saveCleaned: suspend UserPreferencesRepository.() -> Unit
    ) {
        userPreferencesRepository.saveCleaned()
        userPreferencesRepository.saveLastDailyMixUpdateTimestamp(0L)
        lastFavoriteSongIdsFlow?.let { favorites ->
            updateDailyMix(favorites)
            userPreferencesRepository.saveLastDailyMixUpdateTimestamp(System.currentTimeMillis())
        }
    }

    /**
     * Force update the daily mix regardless of day.
     */
    fun forceUpdate(favoriteSongIdsFlow: kotlinx.coroutines.flow.Flow<Set<String>>) {
        scope?.launch {
            updateDailyMix(favoriteSongIdsFlow)
            userPreferencesRepository.saveLastDailyMixUpdateTimestamp(System.currentTimeMillis())
        }
    }

    /**
     * Check if daily mix needs updating (new day) and update if so.
     */
    fun checkAndUpdateIfNeeded(favoriteSongIdsFlow: kotlinx.coroutines.flow.Flow<Set<String>>) {
        lastFavoriteSongIdsFlow = favoriteSongIdsFlow
        scope?.launch {
            val lastUpdate = userPreferencesRepository.lastDailyMixUpdateFlow.first()
            val today = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
            val lastUpdateDay = Calendar.getInstance().apply {
                timeInMillis = lastUpdate
            }.get(Calendar.DAY_OF_YEAR)

            if (today != lastUpdateDay) {
                updateDailyMix(favoriteSongIdsFlow)
                userPreferencesRepository.saveLastDailyMixUpdateTimestamp(System.currentTimeMillis())
            }
        }
    }

    /**
     * Set the daily mix songs directly (used for AI-generated mixes).
     */
    fun setDailyMixSongs(songs: List<Song>) {
        val localSongs = OfflineSongFilter.filter(songs)
        _dailyMixSongs.value = localSongs.toImmutableList()
        scope?.launch {
            userPreferencesRepository.saveDailyMixSongIds(localSongs.map { it.id })
        }
    }

    /**
     * Get a candidate pool for AI playlist generation.
     */
    suspend fun getCandidatePool(
        allSongs: List<Song>,
        favoriteIds: Set<String>,
        maxSize: Int = 100
    ): List<Song> {
        return dailyMixManager.generateDailyMix(OfflineSongFilter.filter(allSongs), favoriteIds, maxSize)
    }

    fun onCleared() {
        updateJob?.cancel()
        scope = null
    }
}
