package com.anoxymoron.tuples

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.anoxymoron.tuples.ui.GameScreen
import com.anoxymoron.tuples.ui.theme.TuplesTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Prevent Android's Recents / app-switcher from snapshotting the live card board
        // while still allowing normal user screenshots.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(false)
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            TuplesTheme {
                val viewModel: GameViewModel = viewModel()
                val state by viewModel.state.collectAsStateWithLifecycle()
                val leaderboard by viewModel.leaderboard.collectAsStateWithLifecycle()
                val lastCompletionRank by viewModel.lastCompletionRank.collectAsStateWithLifecycle()

                // Auto-pause whenever the activity leaves the foreground; stay paused on return.
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner, viewModel) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_PAUSE) {
                            viewModel.onPauseGame()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                GameScreen(
                    state = state,
                    leaderboard = leaderboard,
                    lastCompletionRank = lastCompletionRank,
                    onPlayerButtonPressed = viewModel::onPlayerButtonPressed,
                    onCardClicked = viewModel::onCardClicked,
                    onPauseGame = viewModel::onPauseGame,
                    onResumeGame = viewModel::onResumeGame,
                    onStartNewGame = viewModel::onStartNewGame,
                    onApplySettings = viewModel::onApplySettings,
                    onClearLeaderboard = viewModel::onClearLeaderboard,
                )
            }
        }
    }
}
