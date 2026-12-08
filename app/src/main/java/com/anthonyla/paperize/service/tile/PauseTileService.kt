package com.anthonyla.paperize.service.tile

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.anthonyla.paperize.domain.repository.SettingsRepository
import com.anthonyla.paperize.domain.usecase.SettingsCoordinator
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Active while wallpaper changing is paused. */
@AndroidEntryPoint
class PauseTileService : TileService() {

    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var coordinator: SettingsCoordinator

    private val scope = MainScope()
    private var listening: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        listening = scope.launch {
            combine(settingsRepository.getScheduleSettingsFlow(), settingsRepository.getWallpaperModeFlow()) { settings, mode ->
                when {
                    settings.activeScreens(mode).isEmpty() -> Tile.STATE_UNAVAILABLE
                    settings.enableChanger -> Tile.STATE_INACTIVE
                    else -> Tile.STATE_ACTIVE
                }
            }.collect { state ->
                qsTile?.let {
                    it.state = state
                    it.updateTile()
                }
            }
        }
    }

    override fun onStopListening() {
        listening?.cancel()
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        scope.launch {
            coordinator.setChangerEnabled(!settingsRepository.getScheduleSettings().enableChanger)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
