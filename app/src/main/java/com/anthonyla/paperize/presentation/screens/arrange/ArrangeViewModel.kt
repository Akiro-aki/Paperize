package com.anthonyla.paperize.presentation.screens.arrange

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.anthonyla.paperize.R
import com.anthonyla.paperize.core.runCatchingCancellable
import com.anthonyla.paperize.domain.model.Wallpaper
import com.anthonyla.paperize.domain.repository.AlbumRepository
import com.anthonyla.paperize.presentation.common.navigation.ArrangeRoute
import com.anthonyla.paperize.presentation.common.stateWhileSubscribed
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class ArrangeViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val albumRepository: AlbumRepository
) : ViewModel() {

    private val albumId = savedStateHandle.toRoute<ArrangeRoute>().albumId

    val wallpapers: StateFlow<List<Wallpaper>?> = albumRepository.getAlbumWallpapersFlow(albumId)
        .stateWhileSubscribed(viewModelScope, null)

    private val _message = MutableStateFlow<Int?>(null)
    val message = _message.asStateFlow()
    private var arrangeJob: Job? = null

    fun dismissMessage() { _message.value = null }

    fun arrange(wallpaperIds: List<String>) {
        // Each save writes the whole order: a newer one replaces any still running
        arrangeJob?.cancel()
        arrangeJob = viewModelScope.launch {
            runCatchingCancellable { albumRepository.arrangeWallpapers(albumId, wallpaperIds) }
                .onFailure { e ->
                    Log.e(TAG, "Could not save the order", e)
                    _message.value = R.string.arrange_failed
                }
        }
    }

    private companion object {
        const val TAG = "ArrangeViewModel"
    }
}
