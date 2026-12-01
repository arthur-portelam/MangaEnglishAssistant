package com.mangaenglish.assistant.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mangaenglish.assistant.AppContainer
import com.mangaenglish.assistant.domain.assistant.AssistantServiceController
import com.mangaenglish.assistant.domain.assistant.AssistantStateRepository
import com.mangaenglish.assistant.domain.permission.OverlayPermissionChecker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(
    private val overlayPermissionChecker: OverlayPermissionChecker,
    private val assistantStateRepository: AssistantStateRepository,
    private val assistantServiceController: AssistantServiceController,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        refreshOverlayPermission()
        observeAssistantState()
    }

    private fun observeAssistantState() {
        viewModelScope.launch {
            assistantStateRepository.state.collect { serviceState ->
                _uiState.update { current ->
                    val error = serviceState.errorMessage
                    current.copy(
                        isAssistantRunning = serviceState.isRunning,
                        isAssistantExpanded = serviceState.isExpanded,
                        statusMessage = when {
                            error != null -> error
                            serviceState.isRunning ->
                                "Assistente flutuante ativo! Abra seu leitor de mangá e toque na bolha \"Aa\"."
                            current.isAssistantRunning && !serviceState.isRunning ->
                                "Assistente flutuante encerrado."
                            else -> current.statusMessage
                        },
                        isPositiveStatus = when {
                            error != null -> false
                            serviceState.isRunning -> true
                            current.isAssistantRunning && !serviceState.isRunning -> false
                            else -> current.isPositiveStatus
                        },
                        snackbarMessage = error ?: current.snackbarMessage,
                    )
                }
                if (serviceState.errorMessage != null) {
                    assistantStateRepository.clearError()
                }
            }
        }
    }

    fun refreshOverlayPermission() {
        val granted = overlayPermissionChecker.canDrawOverlays()
        val lowRam = overlayPermissionChecker.isLowRamDevice()
        _uiState.update { current ->
            current.copy(
                hasOverlayPermission = granted,
                isLowRamDevice = lowRam,
                statusMessage = if (granted && !current.isPositiveStatus && !current.isAssistantRunning) {
                    null
                } else {
                    current.statusMessage
                },
            )
        }
    }

    fun onToggleAssistantClick() {
        if (_uiState.value.isAssistantRunning) {
            assistantServiceController.stopAssistant()
            _uiState.update {
                it.copy(
                    statusMessage = "Assistente flutuante encerrado.",
                    isPositiveStatus = false,
                    snackbarMessage = "Assistente parado.",
                )
            }
            return
        }

        val granted = overlayPermissionChecker.canDrawOverlays()
        if (!granted) {
            _uiState.update {
                it.copy(
                    hasOverlayPermission = false,
                    isPositiveStatus = false,
                    statusMessage = "Permissão de sobreposição pendente. Conceda acesso antes de iniciar.",
                    snackbarMessage = "Conceda a permissão de sobreposição primeiro.",
                )
            }
            return
        }

        assistantStateRepository.clearError()
        assistantServiceController.startAssistant()
        _uiState.update {
            it.copy(
                hasOverlayPermission = true,
                isPositiveStatus = true,
                statusMessage = "Iniciando bolha flutuante...",
                snackbarMessage = "Assistente flutuante iniciado!",
            )
        }
    }

    fun onSnackbarShown() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    companion object {
        fun provideFactory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(HomeViewModel::class.java)) {
                        return HomeViewModel(
                            overlayPermissionChecker = container.overlayPermissionChecker,
                            assistantStateRepository = container.assistantStateRepository,
                            assistantServiceController = container.assistantServiceController,
                        ) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
    }
}
