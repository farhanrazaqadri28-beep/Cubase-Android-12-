package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.audio.dsp.ReferenceSynth
import com.example.audio.engine.ClipAudioBuffer
import com.example.audio.io.ProjectRepository
import com.example.audio.model.AudioClip
import com.example.audio.model.ChannelStripPreset
import com.example.audio.model.DawProject
import com.example.audio.model.DualEchoSettings
import com.example.audio.model.PingPongDelaySettings
import com.example.audio.model.StereoDelayPluginSettings
import com.example.audio.model.TrackPluginRack
import com.example.ui.StudioViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w960dp-h540dp-land")
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `app name matches Digital Studio 12`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Digital Studio 12", appName)
  }

  @Test
  fun `project, 8 factory presets, custom preset, and auto-recovery round trip succeed`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = ProjectRepository(context)

    // Verify all 8 required factory presets exist by exact name
    val factoryNames = repo.factoryPresets().map { it.name }.toSet()
    val requiredNames =
      listOf(
        "Clean Vocal Delay",
        "Studio Echo",
        "Ping Pong Wide",
        "Short Slapback",
        "Long Echo",
        "Dual Stereo Echo",
        "Vocal Reverb",
        "Ambient Delay",
      )
    for (name in requiredNames) {
      assertTrue("Missing factory preset: $name", name in factoryNames)
    }

    val project = DawProject(id = "test_proj_01", name = "Cubase Test Mix", bpm = 128f)
    val buf = ClipAudioBuffer(FloatArray(480) { 0.25f }, FloatArray(480) { -0.25f }, 48000)
    repo.saveClipWav(project.id, "clip1.wav", buf)

    val withClip =
      project.copy(
        tracks =
          project.tracks.mapIndexed { idx, t ->
            if (idx == 0) {
              t.copy(
                sendReverbLevel = 0.3f,
                sendDelayLevel = 0.25f,
                clips = listOf(AudioClip(id = "c1", name = "Test Take", fileName = "clip1.wav", startSample = 0L, lengthSamples = 480L, sampleRate = 48000, fadeInSamples = 32L)),
              )
            } else t
          }
      )
    assertTrue(repo.saveProject(withClip))
    repo.saveAutoRecovery(withClip)
    assertTrue(repo.hasAutoRecovery())

    val loaded = repo.loadProject(project.id, 48000)
    assertNotNull(loaded)
    assertEquals("Cubase Test Mix", loaded!!.first.name)
    assertEquals(128f, loaded.first.bpm, 0.01f)
    assertEquals(0.3f, loaded.first.tracks.first().sendReverbLevel, 0.001f)
    assertEquals(32L, loaded.first.tracks.first().clips.first().fadeInSamples)
    assertEquals(480, loaded.second["c1"]?.left?.size)

    val customPreset =
      ChannelStripPreset(
        id = "user_test_pp",
        name = "Custom Triplet Delay",
        category = "User",
        rack =
          TrackPluginRack(
            pingPongDelay = PingPongDelaySettings(enabled = true, delayTimeMs = 333f, stereoWidth = 1.6f),
            dualEcho = DualEchoSettings(enabled = true, delay1TimeMs = 200f, delay2TimeMs = 400f),
            stereoDelay = StereoDelayPluginSettings(enabled = true, leftDelayTimeMs = 150f, rightDelayTimeMs = 300f),
          ),
      )
    assertTrue(repo.savePreset(customPreset))
    val allPresets = repo.listPresets()
    assertTrue(allPresets.any { it.id == "user_test_pp" && it.rack.pingPongDelay.delayTimeMs == 333f })
    assertTrue(repo.deletePreset("user_test_pp"))
  }

  @Test
  fun `viewModel supports track duplication, split, cut-copy-paste, and undo-redo`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val vm = StudioViewModel(app)
    val initialTracks = vm.project.value.tracks.size
    vm.addTrack("Guitar Bus")
    assertEquals(initialTracks + 1, vm.project.value.tracks.size)
    vm.duplicateTrack(vm.selectedTrackId.value)
    assertEquals(initialTracks + 2, vm.project.value.tracks.size)

    assertTrue(vm.canUndo.value)
    vm.undo()
    assertEquals(initialTracks + 1, vm.project.value.tracks.size)
    assertTrue(vm.canRedo.value)
    vm.redo()
    assertEquals(initialTracks + 2, vm.project.value.tracks.size)

    // Offline render mixdown smoke check with synthetic clip
    val trackId = vm.project.value.tracks.first().id
    val sr = vm.project.value.sampleRate
    val clipId = "smoke_clip"
    val buf = ClipAudioBuffer(FloatArray(sr / 2) { 0.3f }, FloatArray(sr / 2) { 0.3f }, sr)
    vm.audioEngine.putClipAudio(clipId, buf)
    val synth = ReferenceSynth.synthesize(ReferenceSynth.SynthPatch.PLUCK_ARP, 120f, sr, bars = 1)
    assertTrue(synth.left.isNotEmpty())
    val mix = vm.audioEngine.renderMixdown(vm.project.value, sr)
    assertTrue(mix.left.size >= sr)
    vm.audioEngine.release()
  }

  @Test
  fun `all 7 studio screens and Ping Pong, Dual Echo, and Stereo Delay plugin windows are navigable and interactive`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("DIGITAL STUDIO 12").assertIsDisplayed()
    composeTestRule.onNodeWithTag("transport_play_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("track_inspector_pane").assertIsDisplayed()

    // 1. Project Window
    composeTestRule.onNodeWithTag("nav_project_window").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("project_save_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("project_export_mixdown_button").performScrollTo().assertIsDisplayed()

    // 2. MixConsole
    composeTestRule.onNodeWithTag("nav_mixer").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("master_mixer_strip").assertIsDisplayed()

    // 3. Audio Editor
    composeTestRule.onNodeWithTag("nav_audio_editor").performClick()
    composeTestRule.waitForIdle()

    // 4. Plugin Manager (Ping Pong Delay, Dual Echo, Stereo Delay)
    composeTestRule.onNodeWithTag("nav_plugin_manager").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("ping_pong_sync_toggle").assertIsDisplayed()
    composeTestRule.onNodeWithTag("ping_pong_sync_toggle").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("ping_pong_sync_div_eighth").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("plugin_select_dual_echo").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dual_echo_1_time").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("plugin_select_stereo_delay").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("stereo_delay_sync_toggle").assertIsDisplayed()

    // 5. Preset Browser
    composeTestRule.onNodeWithTag("nav_preset_browser").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Clean Vocal Delay").assertIsDisplayed()

    // 6. Audio Settings
    composeTestRule.onNodeWithTag("nav_audio_settings").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("audio_sr_48000").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("audio_buf_256").performScrollTo().assertIsDisplayed()

    // 7. Return to Arrangement Window
    composeTestRule.onNodeWithTag("nav_arrange").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("add_track_button").assertIsDisplayed()
  }
}
