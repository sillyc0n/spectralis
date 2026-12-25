package com.spectralis.app.wave

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spectralis.storage.WaveRepository
import com.spectralis.waves.WaveSetup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One wave bench, saved under [id] after every change. */
class WaveViewModel(
    repository: WaveRepository,
    id: String,
    start: WaveSetup,
    /** Outlives the screen, so that the last change is saved too. */
    saveScope: CoroutineScope,
    accepts: (WaveSetup) -> Boolean = { true },
) : ViewModel() {
    private val _setup = MutableStateFlow<WaveSetup?>(null)

    /** Null until the saved setup has been read. */
    val setup: StateFlow<WaveSetup?> = _setup.asStateFlow()

    /** One writer keeps the order; changes it can't keep up with are skipped, but never the last. */
    private val unsaved = Channel<WaveSetup>(Channel.CONFLATED)

    init {
        viewModelScope.launch { _setup.value = repository.load(id)?.takeIf(accepts) ?: start }
        saveScope.launch { for (setup in unsaved) repository.save(id, setup) }
    }

    fun change(to: WaveSetup) {
        _setup.value = to
        unsaved.trySend(to)
    }

    override fun onCleared() {
        unsaved.close()
    }
}
