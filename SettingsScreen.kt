package com.aideck.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.aideck.mobile.data.ApiAccount
import com.aideck.mobile.data.ApiProtocol
import com.aideck.mobile.data.AppVaultState
import com.aideck.mobile.data.ProxySettings
import com.aideck.mobile.data.ProxyType
import com.aideck.mobile.data.WEB_PRESETS
import com.aideck.mobile.data.WebAccount

@Composable
fun SettingsScreen(
    state: AppVaultState,
    openAddWebImmediately: Boolean,
    onConsumedAddWebTrigger: () -> Unit,
    onSaveWebAccount: (WebAccount) -> Unit,
    onDeleteWebAccount: (WebAccount) -> Unit,
    onSaveApiAccount: (ApiAccount) -> Unit,
    onDeleteApiAccount: (String) -> Unit,
    onTestApiAccount: (ApiAccount, (String) -> Unit) -> Unit,
    onSetPin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onSetAutoLock: (Boolean) -> Unit,
    onLockNow: () -> Unit,
    onToggleTheme: () -> Unit,
    onExportBackup: (String) -> Unit,
    onImportBackup: (String) -> Unit
) {
    var editingWeb by remember { mutableStateOf<WebAccount?>(null) }
    var showNewWeb by remember { mutableStateOf(false) }
    var editingApi by remember { mutableStateOf<ApiAccount?>(null) }
    var showNewApi by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var backupDialogMode by remember { mutableStateOf<String?>(null) } // "export" or "import"
    var testResult by remember { mutableStateOf<String?>(null) }

    if (openAddWebImmediately) {
        showNewWeb = true
        onConsumedAddWebTrigger()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }

        // Section 1: Web Accounts (Isolated Containers)
        item {
            SectionHeader(
                title = "Web Accounts (Isolated Containers)",
                actionLabel = "Add Web",
                onAction = { showNewWeb = true }
            )
        }
        items(state.webAccounts, key = { it.id }) { acc ->
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(acc.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${acc.provider} · ${acc.category} · ${acc.proxy.summary()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            acc.url,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = { editingWeb = acc }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onDeleteWebAccount(acc) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Section 2: API Accounts (Broadcast, Group Chat & Manager AI)
        item {
            Spacer(Modifier.height(6.dp))
            SectionHeader(
                title = "API Accounts (Broadcast & Group Chat)",
                actionLabel = "Add API",
                onAction = { showNewApi = true }
            )
        }
        if (state.apiAccounts.isEmpty()) {
            item {
                Text(
                    "No API accounts added. Add Gemini, OpenRouter, DeepSeek, Claude, OpenAI, or Grok to power Broadcast and Group Chat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(state.apiAccounts, key = { it.id }) { acc ->
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(acc.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${acc.protocol.label} · ${acc.model}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Proxy: ${acc.proxy.summary()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = {
                        testResult = "Testing ${acc.name}..."
                        onTestApiAccount(acc) { res -> testResult = "${acc.name}: $res" }
                    }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Test", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { editingApi = acc }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onDeleteApiAccount(acc.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        if (testResult != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        testResult.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        // Section 3: Security & Appearance
        item {
            Spacer(Modifier.height(6.dp))
            Text("Security, Backup & UI", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Local PIN Lock", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (state.security.pinEnabled) "Active (PBKDF2-SHA256)" else "Disabled",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (state.security.pinEnabled) {
                                OutlinedButton(
                                    onClick = onLockNow,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Lock")
                                }
                                TextButton(onClick = onDisablePin) { Text("Disable") }
                            } else {
                                Button(
                                    onClick = { showPinDialog = true },
                                    shape = RoundedCornerShape(6.dp)
                                ) { Text("Set PIN") }
                            }
                        }
                    }

                    if (state.security.pinEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Auto-lock on app background", style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = state.security.autoLockOnBackground,
                                onCheckedChange = onSetAutoLock
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Dark Flat Theme", style = MaterialTheme.typography.titleSmall)
                        Switch(checked = state.darkTheme, onCheckedChange = { onToggleTheme() })
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    Text("Encrypted Local Backup (.aideck)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Exports/imports accounts, API keys, proxies, and chats encrypted with AES-256-GCM. Browser cookies remain inside Android WebView storage.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { backupDialogMode = "export" },
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export")
                        }
                        OutlinedButton(
                            onClick = { backupDialogMode = "import" },
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import")
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    // Dialogs
    if (showNewWeb || editingWeb != null) {
        WebAccountEditorDialog(
            initial = editingWeb,
            onDismiss = {
                showNewWeb = false
                editingWeb = null
            },
            onSave = { saved ->
                onSaveWebAccount(saved)
                showNewWeb = false
                editingWeb = null
            }
        )
    }

    if (showNewApi || editingApi != null) {
        ApiAccountEditorDialog(
            initial = editingApi,
            onDismiss = {
                showNewApi = false
                editingApi = null
            },
            onSave = { saved ->
                onSaveApiAccount(saved)
                showNewApi = false
                editingApi = null
            }
        )
    }

    if (showPinDialog) {
        SetPinDialog(
            onDismiss = { showPinDialog = false },
            onSave = { pin ->
                onSetPin(pin)
                showPinDialog = false
            }
        )
    }

    if (backupDialogMode != null) {
        val mode = backupDialogMode!!
        PassphraseDialog(
            title = if (mode == "export") "Encrypt Backup File" else "Decrypt Backup File",
            confirmLabel = if (mode == "export") "Choose Save Location" else "Choose Backup File",
            onDismiss = { backupDialogMode = null },
            onConfirm = { pass ->
                backupDialogMode = null
                if (mode == "export") onExportBackup(pass) else onImportBackup(pass)
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String, actionLabel: String, onAction: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        TextButton(onClick = onAction) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(actionLabel)
        }
    }
}

@Composable
private fun WebAccountEditorDialog(
    initial: WebAccount?,
    onDismiss: () -> Unit,
    onSave: (WebAccount) -> Unit
) {
    var provider by remember { mutableStateOf(initial?.provider ?: WEB_PRESETS.first().provider) }
    var name by remember { mutableStateOf(initial?.name ?: WEB_PRESETS.first().defaultName) }
    var url by remember { mutableStateOf(initial?.url ?: WEB_PRESETS.first().url) }
    var category by remember { mutableStateOf(initial?.category ?: "General") }
    var desktopMode by remember { mutableStateOf(initial?.desktopMode ?: false) }
    var proxyType by remember { mutableStateOf(initial?.proxy?.type ?: ProxyType.NONE) }
    var proxyHost by remember { mutableStateOf(initial?.proxy?.host ?: "") }
    var proxyPort by remember { mutableStateOf((initial?.proxy?.port ?: 8080).toString()) }
    var proxyUser by remember { mutableStateOf(initial?.proxy?.username ?: "") }
    var proxyPass by remember { mutableStateOf(initial?.proxy?.password ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Web AI Account" else "Edit Web Account") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WEB_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = provider == preset.provider,
                            onClick = {
                                provider = preset.provider
                                if (initial == null) {
                                    name = preset.defaultName
                                    url = preset.url
                                }
                            },
                            label = { Text(preset.provider) }
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category Tag") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Desktop User-Agent", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = desktopMode, onCheckedChange = { desktopMode = it })
                }

                ProxyEditorSection(
                    proxyType = proxyType,
                    onTypeChange = { proxyType = it },
                    host = proxyHost,
                    onHostChange = { proxyHost = it },
                    port = proxyPort,
                    onPortChange = { proxyPort = it },
                    user = proxyUser,
                    onUserChange = { proxyUser = it },
                    pass = proxyPass,
                    onPassChange = { proxyPass = it },
                    note = "WebView proxy applies to the active WebView session when you switch to this account."
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanUrl = url.trim().let {
                        if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
                    }
                    val proxy = ProxySettings(
                        type = proxyType,
                        host = proxyHost.trim(),
                        port = proxyPort.toIntOrNull() ?: 8080,
                        username = proxyUser.trim(),
                        password = proxyPass
                    )
                    val account = if (initial != null) {
                        initial.copy(
                            name = name.trim().ifBlank { provider },
                            provider = provider,
                            url = cleanUrl,
                            category = category.trim().ifBlank { "General" },
                            desktopMode = desktopMode,
                            proxy = proxy
                        )
                    } else {
                        WebAccount(
                            name = name.trim().ifBlank { provider },
                            provider = provider,
                            url = cleanUrl,
                            category = category.trim().ifBlank { "General" },
                            desktopMode = desktopMode,
                            proxy = proxy
                        )
                    }
                    onSave(account)
                },
                enabled = url.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ApiAccountEditorDialog(
    initial: ApiAccount?,
    onDismiss: () -> Unit,
    onSave: (ApiAccount) -> Unit
) {
    var protocol by remember { mutableStateOf(initial?.protocol ?: ApiProtocol.GEMINI) }
    var name by remember { mutableStateOf(initial?.name ?: "Gemini Flash") }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: protocol.defaultBaseUrl) }
    var model by remember { mutableStateOf(initial?.model ?: protocol.defaultModel) }
    var apiKey by remember { mutableStateOf(initial?.apiKey ?: "") }
    var systemPrompt by remember { mutableStateOf(initial?.systemPrompt ?: "") }
    var proxyType by remember { mutableStateOf(initial?.proxy?.type ?: ProxyType.NONE) }
    var proxyHost by remember { mutableStateOf(initial?.proxy?.host ?: "") }
    var proxyPort by remember { mutableStateOf((initial?.proxy?.port ?: 8080).toString()) }
    var proxyUser by remember { mutableStateOf(initial?.proxy?.username ?: "") }
    var proxyPass by remember { mutableStateOf(initial?.proxy?.password ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add API Account" else "Edit API Account") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ApiProtocol.entries.forEach { proto ->
                        FilterChip(
                            selected = protocol == proto,
                            onClick = {
                                protocol = proto
                                baseUrl = proto.defaultBaseUrl
                                model = proto.defaultModel
                                if (initial == null) name = proto.label.substringBefore(" ")
                            },
                            label = { Text(proto.label.substringBefore(" ")) }
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = systemPrompt,
                    onValueChange = { systemPrompt = it },
                    label = { Text("System Prompt (Optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                ProxyEditorSection(
                    proxyType = proxyType,
                    onTypeChange = { proxyType = it },
                    host = proxyHost,
                    onHostChange = { proxyHost = it },
                    port = proxyPort,
                    onPortChange = { proxyPort = it },
                    user = proxyUser,
                    onUserChange = { proxyUser = it },
                    pass = proxyPass,
                    onPassChange = { proxyPass = it },
                    note = "API accounts use dedicated independent OkHttp proxy clients."
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val proxy = ProxySettings(
                        type = proxyType,
                        host = proxyHost.trim(),
                        port = proxyPort.toIntOrNull() ?: 8080,
                        username = proxyUser.trim(),
                        password = proxyPass
                    )
                    val account = if (initial != null) {
                        initial.copy(
                            name = name.trim().ifBlank { protocol.label },
                            protocol = protocol,
                            baseUrl = baseUrl.trim(),
                            apiKey = apiKey.trim(),
                            model = model.trim(),
                            systemPrompt = systemPrompt.trim(),
                            proxy = proxy
                        )
                    } else {
                        ApiAccount(
                            name = name.trim().ifBlank { protocol.label },
                            protocol = protocol,
                            baseUrl = baseUrl.trim(),
                            apiKey = apiKey.trim(),
                            model = model.trim(),
                            systemPrompt = systemPrompt.trim(),
                            proxy = proxy
                        )
                    }
                    onSave(account)
                },
                enabled = model.isNotBlank() && baseUrl.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ProxyEditorSection(
    proxyType: ProxyType,
    onTypeChange: (ProxyType) -> Unit,
    host: String,
    onHostChange: (String) -> Unit,
    port: String,
    onPortChange: (String) -> Unit,
    user: String,
    onUserChange: (String) -> Unit,
    pass: String,
    onPassChange: (String) -> Unit,
    note: String
) {
    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
    Text("Per-Account Proxy", style = MaterialTheme.typography.titleSmall)
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ProxyType.entries.forEach { t ->
            FilterChip(
                selected = proxyType == t,
                onClick = { onTypeChange(t) },
                label = { Text(t.label.substringBefore(" ")) }
            )
        }
    }
    if (proxyType != ProxyType.NONE) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = host,
                onValueChange = onHostChange,
                label = { Text("Host / IP") },
                singleLine = true,
                modifier = Modifier.weight(2f)
            )
            OutlinedTextField(
                value = port,
                onValueChange = onPortChange,
                label = { Text("Port") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = user,
                onValueChange = onUserChange,
                label = { Text("User (opt)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = pass,
                onValueChange = onPassChange,
                label = { Text("Pass (opt)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            note,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SetPinDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    val valid = pin1.length in 4..8 && pin1.all { it.isDigit() } && pin1 == pin2

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Local PIN (4–8 digits)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pin1,
                    onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pin1 = it },
                    label = { Text("New PIN") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = pin2,
                    onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pin2 = it },
                    label = { Text("Confirm PIN") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(pin1) }, enabled = valid) { Text("Enable PIN") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PassphraseDialog(
    title: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = passphrase,
                onValueChange = { passphrase = it },
                label = { Text("Backup Passphrase (min 6 chars)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(passphrase) },
                enabled = passphrase.length >= 6
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
