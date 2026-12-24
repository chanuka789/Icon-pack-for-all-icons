package com.iconpackforall.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.iconpackforall.app.ui.StudioApp
import com.iconpackforall.app.ui.StudioViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: StudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { StudioApp(viewModel) }
    }

    override fun onResume() {
        super.onResume()
        // The pack is installed and removed in Android's own screens
        viewModel.refreshInstalledPack()
    }
}
