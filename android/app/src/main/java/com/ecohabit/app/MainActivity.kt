package com.ecohabit.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ecohabit.app.ui.analyze.AnalyzeScreen
import com.ecohabit.app.ui.analyze.AnalyzeViewModel
import com.ecohabit.app.ui.history.HistoryScreen
import com.ecohabit.app.ui.history.HistoryViewModel
import com.ecohabit.app.ui.progress.ProgressScreen
import com.ecohabit.app.ui.progress.ProgressViewModel
import com.ecohabit.app.ui.theme.EcoHabitTheme

/** The two tabs of the bottom bar. */
private enum class Tab { ANALYZE, HISTORY, PROGRESS }

class MainActivity : ComponentActivity() {

    private val app: EcoHabitApp get() = application as EcoHabitApp

    // ViewModels with their dependencies. The backend address comes from local.properties.
    private val analyzeViewModel: AnalyzeViewModel by viewModels {
        viewModelFactory {
            initializer {
                AnalyzeViewModel(
                    repository = app.ecoRepository,
                    history = app.historyRepository,
                )
            }
        }
    }

    private val historyViewModel: HistoryViewModel by viewModels {
        viewModelFactory { initializer { HistoryViewModel(app.historyRepository, app.ecoRepository) } }
    }

    private val progressViewModel: ProgressViewModel by viewModels {
        viewModelFactory { initializer { ProgressViewModel(app.historyRepository, app.coachRepository) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EcoHabitTheme {
                // rememberSaveable: the selected tab survives screen rotation.
                var tab by rememberSaveable { mutableStateOf(Tab.ANALYZE) }
                val openRecord by historyViewModel.openRecord.collectAsStateWithLifecycle()
                // System Back closes the details of a history record instead of leaving the app.
                BackHandler(enabled = tab == Tab.HISTORY && openRecord != null) { historyViewModel.closeDetails() }
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = tab == Tab.ANALYZE,
                                onClick = { tab = Tab.ANALYZE },
                                icon = { Text("🌱") },
                                label = { Text(stringResource(R.string.tab_analyze)) },
                            )
                            NavigationBarItem(
                                selected = tab == Tab.HISTORY,
                                onClick = { tab = Tab.HISTORY },
                                icon = { Text("🕘") },
                                label = { Text(stringResource(R.string.tab_history)) },
                            )
                            NavigationBarItem(
                                selected = tab == Tab.PROGRESS,
                                onClick = { tab = Tab.PROGRESS },
                                icon = { Text("🏆") },
                                label = { Text(stringResource(R.string.tab_progress)) },
                            )
                        }
                    },
                ) { innerPadding ->
                    val content = Modifier.padding(innerPadding)
                    when (tab) {
                        Tab.ANALYZE -> AnalyzeScreen(viewModel = analyzeViewModel, modifier = content)
                        Tab.HISTORY -> HistoryScreen(viewModel = historyViewModel, modifier = content)
                        Tab.PROGRESS -> ProgressScreen(viewModel = progressViewModel, modifier = content)
                    }
                }
            }
        }
    }
}
