package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.DigitalStudioApp
import com.example.ui.StudioViewModel
import com.example.ui.theme.DigitalStudioTheme

class MainActivity : ComponentActivity() {

  private val studioViewModel: StudioViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      DigitalStudioTheme {
        val project by studioViewModel.project.collectAsStateWithLifecycle()
        val selectedTrackId by studioViewModel.selectedTrackId.collectAsStateWithLifecycle()
        val exportConfig by studioViewModel.exportConfig.collectAsStateWithLifecycle()

        var hasMicPermission by remember {
          mutableStateOf(
            ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) ==
              PackageManager.PERMISSION_GRANTED
          )
        }

        LaunchedEffect(hasMicPermission) {
          studioViewModel.setMicPermissionGranted(hasMicPermission)
        }

        val micPermissionLauncher =
          rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            hasMicPermission = granted
            studioViewModel.setMicPermissionGranted(granted)
          }

        val audioImportLauncher =
          rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
              val targetId =
                if (project.tracks.any { it.id == selectedTrackId }) selectedTrackId
                else project.tracks.first().id
              studioViewModel.importAudioFromUri(uri, targetId)
            }
          }

        val wavExportLauncher =
          rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri ->
            if (uri != null) {
              studioViewModel.exportMixdownToUri(uri)
            }
          }

        val m4aExportLauncher =
          rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/mp4")) { uri ->
            if (uri != null) {
              studioViewModel.exportMixdownToUri(uri)
            }
          }

        DigitalStudioApp(
          viewModel = studioViewModel,
          hasMicPermission = hasMicPermission,
          onRequestMicPermission = {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
          },
          onLaunchAudioImport = {
            audioImportLauncher.launch(arrayOf("audio/*"))
          },
          onLaunchMixdownExport = {
            val safeName = project.name.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "DigitalStudio12_Mix" }
            val ext = exportConfig.format.extension
            if (ext == "m4a") {
              m4aExportLauncher.launch("$safeName.m4a")
            } else {
              wavExportLauncher.launch("$safeName.wav")
            }
          },
        )
      }
    }
  }
}
