package com.mangaenglish.assistant.presentation.home

data class HomeUiState(
    val hasOverlayPermission: Boolean = false,
    val isLowRamDevice: Boolean = false,
    val isAssistantRunning: Boolean = false,
    val isAssistantExpanded: Boolean = false,
    val statusMessage: String? = null,
    val isPositiveStatus: Boolean = false,
    val snackbarMessage: String? = null,
)
