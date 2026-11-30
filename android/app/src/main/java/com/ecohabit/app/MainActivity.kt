package com.ecohabit.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ecohabit.app.data.NetworkEcoRepository
import com.ecohabit.app.data.remote.createEcoApi
import com.ecohabit.app.ui.analyze.AnalyzeScreen
import com.ecohabit.app.ui.analyze.AnalyzeViewModel
import com.ecohabit.app.ui.theme.EcoHabitTheme

class MainActivity : ComponentActivity() {

    // Creates the ViewModel with its dependencies. The backend address comes from local.properties.
    private val viewModel: AnalyzeViewModel by viewModels {
        viewModelFactory {
            initializer {
                AnalyzeViewModel(
                    repository = NetworkEcoRepository(createEcoApi(BuildConfig.BACKEND_URL)),
                    history = (application as EcoHabitApp).historyRepository,
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EcoHabitTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    AnalyzeScreen(viewModel = viewModel, modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}
