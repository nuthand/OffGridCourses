/*  Copyright (C) 2026 OffGrid Courses contributors

    This file is part of OffGrid Courses.

    OffGrid Courses is free software: you can redistribute it and/or modify
    it under the terms of the GNU Affero General Public License as published
    by the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    OffGrid Courses is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU Affero General Public License for more details.

    You should have received a copy of the GNU Affero General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>. */
package io.github.nuthand.offgridcourses

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nuthand.offgridcourses.log.TransferLog
import io.github.nuthand.offgridcourses.ui.HomeScreen
import io.github.nuthand.offgridcourses.ui.LocalUnits
import io.github.nuthand.offgridcourses.ui.PacingActions
import io.github.nuthand.offgridcourses.ui.PacingProfileEditScreen
import io.github.nuthand.offgridcourses.ui.PacingProfilesScreen
import io.github.nuthand.offgridcourses.ui.ReviewActions
import io.github.nuthand.offgridcourses.ui.SettingsActions
import io.github.nuthand.offgridcourses.ui.ReviewScreen
import io.github.nuthand.offgridcourses.ui.WaypointEditorScreen
import io.github.nuthand.offgridcourses.ui.SettingsScreen
import io.github.nuthand.offgridcourses.ui.WaypointActions
import io.github.nuthand.offgridcourses.ui.WatchPickerScreen
import io.github.nuthand.offgridcourses.ui.theme.OffGridTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    /** Bluetooth turned on or off while the app is open, for example from the notification shade. */
    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_ON -> viewModel.onBluetoothChanged(true)
                BluetoothAdapter.STATE_OFF -> viewModel.onBluetoothChanged(false)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        TransferLog.init(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A file shared from another app. Not again after a rotation: the view model still has it.
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            OffGridTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                val screen by viewModel.screen.collectAsStateWithLifecycle()

                // The app disconnects when the screen goes off, so it stays on while sending.
                val view = LocalView.current
                DisposableEffect(view, state.sending) {
                    view.keepScreenOn = state.sending
                    onDispose { view.keepScreenOn = false }
                }

                val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                    viewModel.refresh()
                }
                val enableBluetoothLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                    viewModel.refresh()
                }
                val gpxLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) viewModel.loadGpx(uri)
                }
                // Many file managers do not know a GPX type, so every file is offered and the content checked.
                val chooseFile = { gpxLauncher.launch(arrayOf("*/*")) }
                val chooseWatch = { viewModel.show(Screen.PICKER) }
                val waypointActions = remember {
                    WaypointActions(
                        onAdd = viewModel::addWaypoint,
                        onUpdate = viewModel::updateWaypoint,
                        onRemove = viewModel::removeWaypoint,
                        onClose = viewModel::closeEditor,
                        onSetFormat = viewModel::setCoordinateFormat,
                        nextName = viewModel::nextWaypointName,
                        routeOf = viewModel::routeOf,
                    )
                }
                val reviewActions = remember {
                    ReviewActions(
                        onBack = { viewModel.back() },
                        onChooseFile = chooseFile,
                        onChooseWatch = chooseWatch,
                        onOpenInMapApp = ::openInMapApp,
                        onFocusItem = viewModel::focusItem,
                        onSelectWaypoint = viewModel::selectWaypoint,
                        onToggleItem = viewModel::toggleItem,
                        onSetName = viewModel::setName,
                        onSetPace = viewModel::setPace,
                        onSetTurns = viewModel::setTurnInstructions,
                        onToggleWaypoint = viewModel::toggleWaypoint,
                        onCheckAllWaypoints = viewModel::checkAllWaypoints,
                        onEditWaypoint = viewModel::openEditWaypoint,
                        onAddWaypoint = viewModel::openAddWaypoint,
                        onSend = viewModel::sendChecked,
                        onCancel = viewModel::disconnect,
                        onSentDone = viewModel::dismissSent,
                    )
                }

                val settingsActions = remember {
                    SettingsActions(
                        onBack = { viewModel.back() },
                        onChooseWatch = chooseWatch,
                        onConnect = { viewModel.connect() },
                        onDisconnect = viewModel::disconnect,
                        onOpenProfiles = viewModel::openProfiles,
                        onSetDebugLog = viewModel::setDebugLog,
                        onSetUnits = viewModel::setUnits,
                        onShareLog = {
                            try {
                                startActivity(TransferLog.shareIntent(this))
                            } catch (e: ActivityNotFoundException) {
                                TransferLog.w("App", "No app to share the log with")
                            }
                        },
                    )
                }
                val pacingActions = remember {
                    PacingActions(
                        onBack = { viewModel.back() },
                        onOpen = viewModel::openProfile,
                        onSave = viewModel::saveProfile,
                        onRemove = viewModel::removeProfile,
                        onReset = viewModel::resetProfiles,
                        newId = viewModel::newProfileId,
                    )
                }

                BackHandler(enabled = screen != Screen.HOME) { viewModel.back() }

                CompositionLocalProvider(LocalUnits provides state.units.units) {
                    when (screen) {
                        Screen.PICKER -> WatchPickerScreen(
                            watches = viewModel.bondedWatches(),
                            currentAddress = state.watch?.address,
                            onPick = {
                                viewModel.selectWatch(it)
                                viewModel.back()
                            },
                            onBack = { viewModel.back() },
                        )

                        Screen.REVIEW -> ReviewScreen(state, reviewActions)

                        Screen.EDITOR -> WaypointEditorScreen(state, waypointActions)

                        Screen.SETTINGS -> SettingsScreen(state, settingsActions)

                        Screen.PROFILES -> PacingProfilesScreen(state, pacingActions)

                        Screen.PROFILE_EDIT -> PacingProfileEditScreen(state, pacingActions)

                        Screen.HOME -> HomeScreen(
                            state = state,
                            onRequestPermission = {
                                if (Build.VERSION.SDK_INT >= 31) permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            },
                            onEnableBluetooth = {
                                try {
                                    enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                } catch (e: SecurityException) {
                                    TransferLog.w("App", "Cannot ask to turn on Bluetooth: $e")
                                }
                            },
                            onChooseWatch = chooseWatch,
                            onChooseFile = chooseFile,
                            onOpenReview = { viewModel.show(Screen.REVIEW) },
                            onOpenSettings = { viewModel.show(Screen.SETTINGS) },
                            onAddWaypoint = viewModel::startNewWaypoint,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /** A route file shared to the app (Share) or opened with it (Open with), or a location (geo: link). */
    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW && intent.data?.scheme.equals("geo", ignoreCase = true)) {
            // Opened again from the recent apps: that waypoint was added the first time.
            if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) viewModel.addGeoLink(intent.dataString)
            return
        }
        val uri: Uri? = when (intent?.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            Intent.ACTION_VIEW -> intent.data
            else -> null
        }
        if (uri != null) {
            TransferLog.i("App", "File received from another app")
            viewModel.loadGpx(uri)
        }
    }

    private fun openInMapApp() {
        val intent = viewModel.mapAppIntent() ?: return
        try {
            val chooser = Intent.createChooser(intent, null)
            // Leave this app out of the list: it is already showing the file.
            chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(this, MainActivity::class.java)))
            startActivity(chooser)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.review_no_map_app, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onStart() {
        super.onStart()
        // Exported, as this comes from Android's Bluetooth app; only the system may send it.
        ContextCompat.registerReceiver(
            this, bluetoothReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED,
        )
    }

    override fun onResume() {
        super.onResume()
        viewModel.onForeground()
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(bluetoothReceiver)
        // No background work: leaving the app ends the connection. Garmin Connect is unaffected.
        if (!isChangingConfigurations) viewModel.disconnect()
    }
}
