package com.toolbox.pocket

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.toolbox.pocket.ui.screens.LightMeterScreen
import com.toolbox.pocket.ui.screens.MetronomeScreen
import com.toolbox.pocket.ui.screens.OverviewScreen
import com.toolbox.pocket.ui.screens.SoundMeterScreen
import com.toolbox.pocket.ui.screens.ThermalScreen
import com.toolbox.pocket.ui.theme.PocketToolboxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PocketToolboxTheme {
                PocketToolboxApp()
            }
        }
    }
}

@Composable
fun PocketToolboxApp(viewModel: ToolboxViewModel = viewModel()) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val lightState by viewModel.lightState.collectAsStateWithLifecycle()
    val soundState by viewModel.soundState.collectAsStateWithLifecycle()
    val thermalState by viewModel.thermalState.collectAsStateWithLifecycle()
    val metronomeState by viewModel.metronomeState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                ToolboxTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        ToolboxTab.OVERVIEW -> Icons.Rounded.GridView
                        ToolboxTab.LIGHT -> Icons.Rounded.WbSunny
                        ToolboxTab.SOUND -> Icons.Rounded.GraphicEq
                        ToolboxTab.THERMAL -> Icons.Rounded.Thermostat
                        ToolboxTab.METRONOME -> Icons.Rounded.MusicNote
                    }
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label, maxLines = 1, softWrap = false) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                ToolboxTab.OVERVIEW -> OverviewScreen(
                    capabilities = viewModel.capabilities,
                    lightState = lightState,
                    soundState = soundState,
                    thermalState = thermalState,
                    metronomeState = metronomeState,
                    onOpenTab = viewModel::selectTab
                )

                ToolboxTab.LIGHT -> LightMeterScreen(
                    state = lightState,
                    hasCameraHardware = viewModel.capabilities.hasAnyCamera,
                    onFrame = viewModel::onCameraLightFrame,
                    onCameraError = viewModel::setCameraError,
                    onTogglePause = viewModel::toggleLightPause,
                    onToggleFacing = viewModel::toggleCameraFacing,
                    onSetMeteringMode = viewModel::setMeteringMode,
                    onSetCalibration = viewModel::setLightCalibrationFactor,
                    onAlignToSensor = viewModel::alignLightToHardwareSensor,
                    onResetStats = viewModel::resetLightStats
                )

                ToolboxTab.SOUND -> SoundMeterScreen(
                    state = soundState,
                    hasMicHardware = viewModel.capabilities.hasMicrophone,
                    onFrame = viewModel::onAudioFrame,
                    onAudioError = viewModel::setAudioError,
                    onTogglePause = viewModel::toggleSoundPause,
                    onSetWeighting = viewModel::setWeightingMode,
                    onSetTimeWeighting = viewModel::setTimeWeighting,
                    onSetRawInput = viewModel::setUseRawInput,
                    onSetCalibrationOffset = viewModel::setSoundCalibrationOffset,
                    onResetStats = viewModel::resetSoundStats
                )

                ToolboxTab.THERMAL -> ThermalScreen(
                    state = thermalState,
                    onUpdateInputs = viewModel::updateThermalInputs,
                    onToggleFahrenheit = viewModel::toggleFahrenheit,
                    onApplyHardwareSensors = viewModel::applyHardwareThermalSensors
                )

                ToolboxTab.METRONOME -> MetronomeScreen(
                    state = metronomeState,
                    readPlaybackSnapshot = viewModel::readMetronomePlaybackSnapshot,
                    onTogglePlay = viewModel::toggleMetronomePlay,
                    onSetBpm = viewModel::setMetronomeBpm,
                    onSetBeatsPerMeasure = viewModel::setMetronomeBeatsPerMeasure,
                    onToggleInfiniteMode = viewModel::toggleMetronomeInfiniteMode,
                    onSetTimbre = viewModel::setMetronomeTimbre,
                    onSetVolume = viewModel::setMetronomeVolume,
                    onTapTempo = viewModel::recordTapTempo
                )
            }
        }
    }
}
