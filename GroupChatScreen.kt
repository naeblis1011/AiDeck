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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.aideck.mobile.data.ApiAccount
import com.aideck.mobile.data.GroupRoom

@Composable
fun GroupChatScreen(
    apiAccounts: List<ApiAccount>,
    room: GroupRoom,
    isBusy: Boolean,
    onToggleParticipant: (String) -> Unit,
    onSelectManager: (String?) -> Unit,
    onToggleAutoSynthesize: (Boolean) -> Unit,
    onSendMessage: (String) -> Unit,
    onSynthesizeNow: () -> Unit,
    onClearChat: () -> Unit,
    onGoToSettings: () -> Unit,
    onCopied: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var showRosterDialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    val managerName = apiAccounts.firstOrNull { it.id == room.managerAccountId }?.name
    val participantNames = apiAccounts.filter { it.id in room.participantIds }.map { it.name }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Group Chat + Manager AI", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = buildString {
                                append("Manager: ${managerName ?: "None"}")
                                append(" · Team: ")
                                append(if (participantNames.isEmpty()) "None" else participantNames.joinToString(", "))
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                    Row {
                        IconButton(onClick = { showRosterDialog = true }) {
                            Icon(Icons.Default.Tune, contentDescription = "Configure team")
                        }
                        if (room.messages.isNotEmpty()) {
                            IconButton(onClick = onClearChat) {
                                Icon(Icons.Default.CleaningServices, contentDescription = "Clear chat")
                            }
                        }
                    }
                }

                if (apiAccounts.isEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Add API accounts in Settings to assemble your AI room.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onGoToSettings) { Text("Add APIs") }
                    }
                } else if (managerName != null && room.messages.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSynthesizeNow,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Manager Verdict Now")
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Messages
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }
            if (room.messages.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("How Group Chat Works", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "1. Tap the tune icon above to pick team participants and an optional Manager AI.
" +
                                "2. Send a task — Manager AI plans the angle, each specialist replies in sequence seeing peer replies, then Manager synthesizes one final verdict.
" +
                                "3. Tip: Tag @AccountName to route a message to one specific specialist.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            items(room.messages, key = { it.id }) { msg ->
                val bg = when {
                    msg.isUser -> MaterialTheme.colorScheme.primaryContainer
                    msg.isManager -> MaterialTheme.colorScheme.surface
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                val border = if (msg.isManager) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = bg,
                    border = BorderStroke(1.dp, border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = buildString {
                                    append(msg.senderName)
                                    if (msg.latencyMs > 0) append(" · ${msg.latencyMs} ms")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (msg.isManager)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (msg.content.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(msg.content))
                                        onCopied("Copied message")
                                    },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        Icons.Default.ContentCopy,
                                        contentDescription = "Copy",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        if (msg.error != null) {
                            Text(
                                msg.error,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            Text(msg.content, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }

        // Composer
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Message the AI room (or @Name)...") },
                    maxLines = 4,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (input.isNotBlank()) {
                            onSendMessage(input)
                            input = ""
                        }
                    },
                    enabled = !isBusy && input.isNotBlank(),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                    }
                }
            }
        }
    }

    if (showRosterDialog) {
        AlertDialog(
            onDismissRequest = { showRosterDialog = false },
            title = { Text("Room Roster & Manager AI") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Participants (Specialists)", style = MaterialTheme.typography.titleSmall)
                    if (apiAccounts.isEmpty()) {
                        Text("No API accounts configured yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        apiAccounts.forEach { acc ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Checkbox(
                                    checked = acc.id in room.participantIds,
                                    onCheckedChange = { onToggleParticipant(acc.id) }
                                )
                                Text("${acc.name} (${acc.model})", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("Manager AI (Coordinator)", style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = room.managerAccountId == null,
                            onClick = { onSelectManager(null) }
                        )
                        Text("No Manager (Roundtable only)", style = MaterialTheme.typography.bodySmall)
                    }
                    apiAccounts.forEach { acc ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = room.managerAccountId == acc.id,
                                onClick = { onSelectManager(acc.id) }
                            )
                            Text(acc.name, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Auto-synthesize final verdict", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = room.autoSynthesize,
                            onCheckedChange = onToggleAutoSynthesize
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRosterDialog = false }) { Text("Done") }
            }
        )
    }
}
