package com.accessai.app.ui.home

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.accessai.app.databinding.ActivityHomeBinding
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/**
 * Accessible Home Screen for AccessAI (Phase 1).
 *
 * Uses ViewBinding + MVVM (StateFlow) so all 7 main controls and the bottom
 * push-to-talk bar provide clear visual and TalkBack-friendly feedback.
 */
class HomeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHomeBinding
    private val viewModel: HomeViewModel by viewModels()
    private var lastAnnouncementCounter = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyWindowInsets()
        setupActionListeners()
        observeUiState()
    }

    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootHome) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.scrollContent.updatePadding(
                top = systemBars.top + resources.getDimensionPixelSize(com.accessai.app.R.dimen.screen_padding),
            )
            binding.voiceBarContainer.updatePadding(
                bottom = systemBars.bottom + 16,
            )
            insets
        }
    }

    private fun setupActionListeners() {
        binding.btnDescribeSurroundings.setOnClickListener {
            viewModel.onActionSelected(HomeAction.DESCRIBE_SURROUNDINGS)
        }
        binding.btnReadText.setOnClickListener {
            viewModel.onActionSelected(HomeAction.READ_TEXT)
        }
        binding.btnIdentifyObjects.setOnClickListener {
            viewModel.onActionSelected(HomeAction.IDENTIFY_OBJECTS)
        }
        binding.btnAskQuestion.setOnClickListener {
            viewModel.onActionSelected(HomeAction.ASK_QUESTION)
        }
        binding.btnHistory.setOnClickListener {
            viewModel.onActionSelected(HomeAction.HISTORY)
        }
        binding.btnSettings.setOnClickListener {
            viewModel.onActionSelected(HomeAction.SETTINGS)
        }
        binding.btnHelp.setOnClickListener {
            viewModel.onActionSelected(HomeAction.HELP)
        }
        binding.btnVoiceCommand.setOnClickListener {
            viewModel.onActionSelected(HomeAction.VOICE_COMMAND)
        }
    }

    private fun observeUiState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    val message = getString(state.statusMessageRes)
                    binding.tvStatusMessage.text = message

                    if (state.announcementCounter > lastAnnouncementCounter) {
                        lastAnnouncementCounter = state.announcementCounter
                        announceAccessibleStatus(message)
                    }
                }
            }
        }
    }

    private fun announceAccessibleStatus(message: String) {
        // tvStatusMessage has android:accessibilityLiveRegion="polite", so updating its text
        // announces the status to TalkBack without stealing focus from the tapped control.
        Snackbar.make(binding.rootHome, message, Snackbar.LENGTH_LONG)
            .setAnchorView(binding.voiceBarContainer)
            .show()
    }
}
