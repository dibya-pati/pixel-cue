package com.pixelcue.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import com.pixelcue.app.ui.screens.PixelCueScreen
import com.pixelcue.app.ui.theme.PixelCueTheme

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: MainViewModel

    private val resumeObserver = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
            viewModel.refreshSystemStatus()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        viewModel = ViewModelProvider(this)[MainViewModel::class.java]
        lifecycle.addObserver(resumeObserver)

        setContent {
            PixelCueTheme {
                PixelCueScreen(viewModel = viewModel)
            }
        }
    }

    override fun onDestroy() {
        lifecycle.removeObserver(resumeObserver)
        super.onDestroy()
    }
}
