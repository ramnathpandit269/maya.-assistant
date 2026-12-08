package com.example.voice

import com.example.model.MayaOrbState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MayaRimSnapshot(
    val orbState: MayaOrbState = MayaOrbState.IDLE,
    val isLiveMode: Boolean = false,
    val audioLevel: Float = 0f
) {
    val isRimActive: Boolean
        get() = orbState != MayaOrbState.IDLE || isLiveMode
}

object MayaRuntimeState {
    private val _snapshot = MutableStateFlow(MayaRimSnapshot())
    val snapshot: StateFlow<MayaRimSnapshot> = _snapshot.asStateFlow()

    fun update(orbState: MayaOrbState, isLiveMode: Boolean, audioLevel: Float) {
        _snapshot.value = MayaRimSnapshot(
            orbState = orbState,
            isLiveMode = isLiveMode,
            audioLevel = audioLevel.coerceIn(0f, 1f)
        )
    }
}
