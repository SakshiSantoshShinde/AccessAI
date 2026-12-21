package com.accessai.app.ui.home

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * ViewModel for the Home Screen.
 * Manages accessible status state independently of the Activity lifecycle.
 */
class HomeViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun onActionSelected(action: HomeAction) {
        _uiState.update { current ->
            current.copy(
                statusMessageRes = action.statusMessageRes,
                lastSelectedAction = action,
                announcementCounter = current.announcementCounter + 1,
            )
        }
    }
}
