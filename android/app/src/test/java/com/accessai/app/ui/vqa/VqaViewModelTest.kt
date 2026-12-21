package com.accessai.app.ui.vqa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VqaViewModelTest {

    @Test
    fun maintainsFollowUpTurnsAndCapsHistoryJson() {
        val vm = VqaViewModel()
        for (i in 1..8) {
            vm.onTurnAnswered("Question $i", "Answer $i", "Done")
        }

        assertEquals(8, vm.uiState.value.turns.size)
        val historyJson = vm.buildHistoryJson(maxTurns = 6)
        assertTrue(historyJson.contains("Question 3"))
        assertTrue(historyJson.contains("Question 8"))
        assertTrue(!historyJson.contains("\"Question 1\""))

        vm.clearConversation("Cleared")
        assertTrue(vm.uiState.value.turns.isEmpty())
    }
}
