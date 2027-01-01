package com.aideck.mobile

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.aideck.mobile.ui.AIDeckTheme
import com.aideck.mobile.ui.BroadcastScreen
import com.aideck.mobile.ui.GroupChatScreen
import com.aideck.mobile.ui.PinLockScreen
import com.aideck.mobile.ui.SettingsScreen
import com.aideck.mobile.ui.WebHubScreen
import com.aideck.mobile.viewmodel.DeckViewModel
import com.aideck.mobile.web.WebPoolManager

class MainActivity : ComponentActivity() {

    private val viewModel: DeckViewModel by viewModels()
    private lateinit var webPool: WebPoolManager

    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var pendingBackupPassphrase: String? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uris = if (result.resultCode == Activity.RESULT_OK) {
            WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        } else {
            null
        }
        pendingFileCallback?.onReceiveValue(uris)
        pendingFileCallback = null
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pass = pendingBackupPassphrase
        pendingBackupPassphrase = null
        if (uri != null && !pass.isNullOrBlank()) {
            try {
                val data = viewModel.createBackupBytes(pass)
                contentResolver.openOutputStream(uri)?.use { it.write(data) }
                viewModel.showBanner("Encrypted backup exported")
            } catch (e: Exception) {
                viewModel.showBanner("Export failed: ${e.localizedMessage}")
            }
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val pass = pendingBackupPassphrase
        pendingBackupPassphrase = null
        if (uri != null && !pass.isNullOrBlank()) {
            try {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Empty file")
                val res = viewModel.restoreBackupBytes(bytes, pass)
                res.onFailure {
                    viewModel.showBanner("Import failed: Wrong passphrase or corrupt file")
                }
            } catch (e: Exception) {
                viewModel.showBanner("Import failed: ${e.localizedMessage}")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        webPool = WebPoolManager(
            context = this,
            onLaunchFileChooser = { intent, callback ->
                pendingFileCallback?.onReceiveValue(null)
                pendingFileCallback = callback
                fileChooserLauncher.launch(intent)
            }
        )

        setContent {
            val state by viewModel.state.collectAsState()
            val isLocked by viewModel.isLocked.collectAsState()
            val pinError by viewModel.pinError.collectAsState()
            val activeWebId by viewModel.activeWebAccountId.collectAsState()
            val broadcastIds by viewModel.selectedBroadcastIds.collectAsState()
            val isBroadcasting by viewModel.isBroadcasting.collectAsState()
            val isGroupBusy by viewModel.isGroupBusy.collectAsState()
            val banner by viewModel.statusBanner.collectAsState()

            var selectedTab by remember { mutableIntStateOf(0) }
            var triggerAddWeb by remember { mutableStateOf(false) }
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(banner) {
                if (banner != null) {
                    snackbarHostState.showSnackbar(banner!!)
                    viewModel.clearBanner()
                }
            }

            AIDeckTheme(darkTheme = state.darkTheme) {
                if (isLocked) {
                    PinLockScreen(
                        errorText = pinError,
                        onSubmitPin = { viewModel.tryUnlock(it) }
                    )
                } else {
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = selectedTab == 0,
                                    onClick = { selectedTab = 0 },
                                    icon = { Icon(Icons.Default.Public, contentDescription = "Web Hub") },
                                    label = { Text("Web Hub") }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 1,
                                    onClick = { selectedTab = 1 },
                                    icon = { Icon(Icons.Default.CompareArrows, contentDescription = "Broadcast") },
                                    label = { Text("Broadcast") }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 2,
                                    onClick = { selectedTab = 2 },
                                    icon = { Icon(Icons.Default.Groups, contentDescription = "Group AI") },
                                    label = { Text("Group AI") }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 3,
                                    onClick = { selectedTab = 3 },
                                    icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                                    label = { Text("Settings") }
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            when (selectedTab) {
                                0 -> WebHubScreen(
                                    accounts = state.webAccounts,
                                    activeAccountId = activeWebId,
                                    webPool = webPool,
                                    onSelectAccount = { viewModel.selectWebAccount(it) },
                                    onToggleDesktopMode = { acc ->
                                        val updated = acc.copy(desktopMode = !acc.desktopMode)
                                        viewModel.saveWebAccount(updated)
                                        webPool.reload(updated.id)
                                    },
                                    onOpenAddAccount = {
                                        triggerAddWeb = true
                                        selectedTab = 3
                                    }
                                )
                                1 -> BroadcastScreen(
                                    apiAccounts = state.apiAccounts,
                                    selectedIds = broadcastIds,
                                    history = state.broadcastHistory,
                                    isRunning = isBroadcasting,
                                    onToggleAccount = { viewModel.toggleBroadcastSelection(it) },
                                    onBroadcast = { viewModel.runBroadcast(it) },
                                    onClearHistory = { viewModel.clearBroadcastHistory() },
                                    onGoToSettings = { selectedTab = 3 },
                                    onCopied = { viewModel.showBanner(it) }
                                )
                                2 -> GroupChatScreen(
                                    apiAccounts = state.apiAccounts,
                                    room = state.groupRoom,
                                    isBusy = isGroupBusy,
                                    onToggleParticipant = { viewModel.toggleGroupParticipant(it) },
                                    onSelectManager = { viewModel.setGroupManager(it) },
                                    onToggleAutoSynthesize = { viewModel.setAutoSynthesize(it) },
                                    onSendMessage = { viewModel.sendGroupMessage(it) },
                                    onSynthesizeNow = { viewModel.synthesizeNow() },
                                    onClearChat = { viewModel.clearGroupChat() },
                                    onGoToSettings = { selectedTab = 3 },
                                    onCopied = { viewModel.showBanner(it) }
                                )
                                3 -> SettingsScreen(
                                    state = state,
                                    openAddWebImmediately = triggerAddWeb,
                                    onConsumedAddWebTrigger = { triggerAddWeb = false },
                                    onSaveWebAccount = { viewModel.saveWebAccount(it) },
                                    onDeleteWebAccount = { acc ->
                                        webPool.deleteProfile(acc)
                                        viewModel.removeWebAccount(acc)
                                    },
                                    onSaveApiAccount = { viewModel.saveApiAccount(it) },
                                    onDeleteApiAccount = { viewModel.removeApiAccount(it) },
                                    onTestApiAccount = { acc, cb -> viewModel.testApiAccount(acc, cb) },
                                    onSetPin = { viewModel.setPin(it) },
                                    onDisablePin = { viewModel.disablePin() },
                                    onSetAutoLock = { viewModel.setAutoLock(it) },
                                    onLockNow = { viewModel.lockNow() },
                                    onToggleTheme = { viewModel.toggleDarkTheme() },
                                    onExportBackup = { pass ->
                                        pendingBackupPassphrase = pass
                                        exportBackupLauncher.launch("aideck-backup.aideck")
                                    },
                                    onImportBackup = { pass ->
                                        pendingBackupPassphrase = pass
                                        importBackupLauncher.launch(arrayOf("*/*"))
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            viewModel.onAppBackgrounded()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            webPool.destroyAll()
        }
    }
}
