package com.accessai.app.ui.home

import com.accessai.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeViewModelTest {

    @Test
    fun initialState_showsWelcomeMessageAndNoSelectedAction() {
        val viewModel = HomeViewModel()
        val state = viewModel.uiState.value

        assertEquals(R.string.home_welcome_message, state.statusMessageRes)
        assertNull(state.lastSelectedAction)
        assertEquals(0, state.announcementCounter)
    }

    @Test
    fun selectingEachAction_updatesStatusMessageAndIncrementsAnnouncementCounter() {
        val viewModel = HomeViewModel()
        var expectedCount = 0

        for (action in HomeAction.entries) {
            viewModel.onActionSelected(action)
            expectedCount++

            val state = viewModel.uiState.value
            assertEquals(action, state.lastSelectedAction)
            assertEquals(action.statusMessageRes, state.statusMessageRes)
            assertEquals(expectedCount, state.announcementCounter)
        }
    }
}
