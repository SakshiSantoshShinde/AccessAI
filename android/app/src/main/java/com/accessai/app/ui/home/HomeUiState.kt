package com.accessai.app.ui.home

import androidx.annotation.StringRes
import com.accessai.app.R

/**
 * Immutable UI state for the accessible Home Screen.
 */
data class HomeUiState(
    @param:StringRes val statusMessageRes: Int = R.string.home_welcome_message,
    val lastSelectedAction: HomeAction? = null,
    val announcementCounter: Int = 0,
)
