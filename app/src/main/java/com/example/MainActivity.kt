package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.ui.screens.MainShell
import com.example.ui.theme.ApexFilesTheme
import com.example.ui.viewmodel.ApexViewModel

class MainActivity : ComponentActivity() {

    private val apexViewModel: ApexViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val styleSettings by apexViewModel.styleSettings.collectAsState()
            ApexFilesTheme(styleSettings = styleSettings) {
                MainShell(
                    viewModel = apexViewModel,
                    onRequestAllFilesAccess = { launchAllFilesAccessSettings() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        apexViewModel.refreshPermissionsState()
    }

    private fun launchAllFilesAccessSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            }.onFailure {
                runCatching {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
            }
        }
    }
}
