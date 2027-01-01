package com.aideck.mobile.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aideck.mobile.data.ApiAccount
import com.aideck.mobile.data.AppVaultState
import com.aideck.mobile.data.BroadcastReply
import com.aideck.mobile.data.BroadcastRun
import com.aideck.mobile.data.CryptoVault
import com.aideck.mobile.data.GroupMessage
import com.aideck.mobile.data.GroupRoom
import com.aideck.mobile.data.WebAccount
import com.aideck.mobile.network.AiApiClient
import com.aideck.mobile.network.ChatTurn
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class DeckViewModel(application: Application) : AndroidViewModel(application) {

    private val vault = CryptoVault(application.applicationContext)
    private val apiClient = AiApiClient()

    private val _state = MutableStateFlow(vault.loadState())
    val state: StateFlow<AppVaultState> = _state.asStateFlow()

    private val _isLocked = MutableStateFlow(_state.value.security.pinEnabled)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _pinError = MutableStateFlow<String?>(null)
    val pinError: StateFlow<String?> = _pinError.asStateFlow()

    private val _activeWebAccountId = MutableStateFlow(_state.value.webAccounts.firstOrNull()?.id)
    val activeWebAccountId: StateFlow<String?> = _activeWebAccountId.asStateFlow()

    private val _selectedBroadcastIds = MutableStateFlow(
        _state.value.apiAccounts.map { it.id }.toSet()
    )
    val selectedBroadcastIds: StateFlow<Set<String>> = _selectedBroadcastIds.asStateFlow()

    private val _isBroadcasting = MutableStateFlow(false)
    val isBroadcasting: StateFlow<Boolean> = _isBroadcasting.asStateFlow()

    private val _isGroupBusy = MutableStateFlow(false)
    val isGroupBusy: StateFlow<Boolean> = _isGroupBusy.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private fun updateAndSave(transform: (AppVaultState) -> AppVaultState) {
        var latest: AppVaultState? = null
        _state.update { current ->
            transform(current).also { latest = it }
        }
        latest?.let { vault.saveState(it) }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun showBanner(msg: String) {
        _statusBanner.value = msg
    }

    // --- Security / PIN Lock ---

    fun onAppBackgrounded() {
        if (_state.value.security.pinEnabled && _state.value.security.autoLockOnBackground) {
            _isLocked.value = true
            _pinError.value = null
        }
    }

    fun lockNow() {
        if (_state.value.security.pinEnabled) {
            _isLocked.value = true
            _pinError.value = null
        }
    }

    fun tryUnlock(pin: String): Boolean {
        val sec = _state.value.security
        val ok = CryptoVault.verifyPin(pin, sec.pinSaltBase64, sec.pinHashBase64)
        if (ok) {
            _isLocked.value = false
            _pinError.value = null
        } else {
            _pinError.value = "Incorrect PIN"
        }
        return ok
    }

    fun setPin(newPin: String) {
        val (salt, hash) = CryptoVault.hashPin(newPin)
        updateAndSave {
            it.copy(
                security = it.security.copy(
                    pinEnabled = true,
                    pinSaltBase64 = salt,
                    pinHashBase64 = hash
                )
            )
        }
        _statusBanner.value = "PIN lock enabled"
    }

    fun disablePin() {
        updateAndSave {
            it.copy(
                security = it.security.copy(
                    pinEnabled = false,
                    pinSaltBase64 = "",
                    pinHashBase64 = ""
                )
            )
        }
        _isLocked.value = false
        _statusBanner.value = "PIN lock disabled"
    }

    fun setAutoLock(enabled: Boolean) {
        updateAndSave {
            it.copy(security = it.security.copy(autoLockOnBackground = enabled))
        }
    }

    fun toggleDarkTheme() {
        updateAndSave { it.copy(darkTheme = !it.darkTheme) }
    }

    // --- Web Accounts ---

    fun selectWebAccount(id: String) {
        _activeWebAccountId.value = id
    }

    fun saveWebAccount(account: WebAccount) {
        updateAndSave { current ->
            val exists = current.webAccounts.any { it.id == account.id }
            val updatedList = if (exists) {
                current.webAccounts.map { if (it.id == account.id) account else it }
            } else {
                current.webAccounts + account
            }
            current.copy(webAccounts = updatedList)
        }
        _activeWebAccountId.value = account.id
    }

    fun removeWebAccount(account: WebAccount) {
        updateAndSave { current ->
            val remaining = current.webAccounts.filterNot { it.id == account.id }
            current.copy(webAccounts = remaining)
        }
        if (_activeWebAccountId.value == account.id) {
            _activeWebAccountId.value = _state.value.webAccounts.firstOrNull()?.id
        }
    }

    // --- API Accounts ---

    fun saveApiAccount(account: ApiAccount) {
        updateAndSave { current ->
            val exists = current.apiAccounts.any { it.id == account.id }
            val updatedList = if (exists) {
                current.apiAccounts.map { if (it.id == account.id) account else it }
            } else {
                current.apiAccounts + account
            }
            current.copy(apiAccounts = updatedList)
        }
        _selectedBroadcastIds.update { it + account.id }
    }

    fun removeApiAccount(accountId: String) {
        updateAndSave { current ->
            val remaining = current.apiAccounts.filterNot { it.id == accountId }
            val cleanedRoom = current.groupRoom.copy(
                participantIds = current.groupRoom.participantIds.filterNot { it == accountId },
                managerAccountId = if (current.groupRoom.managerAccountId == accountId) null else current.groupRoom.managerAccountId
            )
            current.copy(apiAccounts = remaining, groupRoom = cleanedRoom)
        }
        _selectedBroadcastIds.update { it - accountId }
    }

    fun testApiAccount(account: ApiAccount, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val res = apiClient.sendChat(
                account = account,
                messages = listOf(ChatTurn("user", "Reply with OK in 3 words or fewer."))
            )
            if (res.error != null) {
                onResult("Failed (${res.latencyMs} ms): ${res.error}")
            } else {
                onResult("Connected (${res.latencyMs} ms): ${res.text.take(80)}")
            }
        }
    }

    // --- Broadcast & Compare ---

    fun toggleBroadcastSelection(accountId: String) {
        _selectedBroadcastIds.update { set ->
            if (accountId in set) set - accountId else set + accountId
        }
    }

    fun runBroadcast(prompt: String) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank() || _isBroadcasting.value) return
        val targets = _state.value.apiAccounts.filter { it.id in _selectedBroadcastIds.value }
        if (targets.isEmpty()) {
            _statusBanner.value = "Select at least one API account first"
            return
        }

        val runId = java.util.UUID.randomUUID().toString()
        val placeholderRun = BroadcastRun(
            id = runId,
            prompt = cleanPrompt,
            replies = targets.map {
                BroadcastReply(
                    accountId = it.id,
                    accountName = it.name,
                    model = it.model,
                    isLoading = true
                )
            }
        )

        updateAndSave { current ->
            current.copy(broadcastHistory = (listOf(placeholderRun) + current.broadcastHistory).take(25))
        }

        viewModelScope.launch {
            _isBroadcasting.value = true
            try {
                val results = targets.map { account ->
                    async {
                        val res = apiClient.sendChat(
                            account = account,
                            messages = listOf(ChatTurn("user", cleanPrompt))
                        )
                        BroadcastReply(
                            accountId = account.id,
                            accountName = account.name,
                            model = account.model,
                            content = res.text,
                            error = res.error,
                            latencyMs = res.latencyMs,
                            isLoading = false
                        )
                    }
                }.awaitAll()

                updateAndSave { current ->
                    current.copy(
                        broadcastHistory = current.broadcastHistory.map { run ->
                            if (run.id == runId) run.copy(replies = results) else run
                        }
                    )
                }
            } finally {
                _isBroadcasting.value = false
            }
        }
    }

    fun clearBroadcastHistory() {
        updateAndSave { it.copy(broadcastHistory = emptyList()) }
    }

    // --- Group Chat + Manager AI ---

    fun toggleGroupParticipant(accountId: String) {
        updateAndSave { current ->
            val ids = current.groupRoom.participantIds
            val next = if (accountId in ids) ids - accountId else ids + accountId
            current.copy(groupRoom = current.groupRoom.copy(participantIds = next))
        }
    }

    fun setGroupManager(accountId: String?) {
        updateAndSave { current ->
            current.copy(groupRoom = current.groupRoom.copy(managerAccountId = accountId))
        }
    }

    fun setAutoSynthesize(enabled: Boolean) {
        updateAndSave { current ->
            current.copy(groupRoom = current.groupRoom.copy(autoSynthesize = enabled))
        }
    }

    fun clearGroupChat() {
        updateAndSave { current ->
            current.copy(groupRoom = current.groupRoom.copy(messages = emptyList()))
        }
    }

    fun sendGroupMessage(text: String) {
        val clean = text.trim()
        if (clean.isBlank() || _isGroupBusy.value) return

        val accountsById = _state.value.apiAccounts.associateBy { it.id }
        val room = _state.value.groupRoom
        val participants = room.participantIds.mapNotNull { accountsById[it] }
        val manager = room.managerAccountId?.let { accountsById[it] }

        if (participants.isEmpty() && manager == null) {
            _statusBanner.value = "Add at least one participant or Manager AI in Group Chat"
            return
        }

        val userMsg = GroupMessage(senderName = "You", isUser = true, content = clean)
        appendGroupMessage(userMsg)

        viewModelScope.launch {
            _isGroupBusy.value = true
            try {
                // Step 1: If a Manager AI is configured alongside participants, let Manager plan/route first
                var activeWorkers = participants
                if (manager != null && participants.isNotEmpty()) {
                    val workerList = participants.joinToString(", ") { "${it.name} (${it.model})" }
                    val planPrompt = buildString {
                        append("You are the Manager AI coordinating a team of AI specialists: $workerList.
")
                        append("Review the user's request below. Give a crisp 2-3 line plan assigning angles to each specialist.
")
                        append("If only specific specialists are needed, mention their exact names. Keep it concise.

")
                        append("Conversation context:
${buildTranscript(_state.value.groupRoom.messages.takeLast(12))}")
                    }
                    val planRes = apiClient.sendChat(
                        account = manager,
                        messages = listOf(ChatTurn("user", planPrompt)),
                        overrideSystemPrompt = "You are a concise, practical Manager AI coordinating multiple AI models."
                    )
                    appendGroupMessage(
                        GroupMessage(
                            senderName = "${manager.name} [Manager Plan]",
                            senderAccountId = manager.id,
                            isManager = true,
                            content = planRes.text.ifBlank { "(No plan text)" },
                            error = planRes.error,
                            latencyMs = planRes.latencyMs
                        )
                    )
                    // If user explicitly mentioned @Name, filter to mentioned workers; otherwise run all workers
                    val mentioned = participants.filter { p ->
                        clean.contains("@${p.name}", ignoreCase = true)
                    }
                    if (mentioned.isNotEmpty()) {
                        activeWorkers = mentioned
                    }
                }

                // Step 2: Run participating AIs sequentially so later models can see earlier peer replies (true group chat)
                val specialistReplies = mutableListOf<Pair<String, String>>()
                for (worker in activeWorkers) {
                    val transcript = buildTranscript(_state.value.groupRoom.messages.takeLast(16))
                    val workerSystem = buildString {
                        append("You are ${worker.name} participating in a multi-AI group chat. ")
                        append("Be direct, add distinct value, and do not repeat what other AIs already said.")
                        if (worker.systemPrompt.isNotBlank()) {
                            append("
Extra instructions: ${worker.systemPrompt}")
                        }
                    }
                    val res = apiClient.sendChat(
                        account = worker,
                        messages = listOf(ChatTurn("user", transcript)),
                        overrideSystemPrompt = workerSystem
                    )
                    appendGroupMessage(
                        GroupMessage(
                            senderName = worker.name,
                            senderAccountId = worker.id,
                            content = res.text,
                            error = res.error,
                            latencyMs = res.latencyMs
                        )
                    )
                    if (res.error == null && res.text.isNotBlank()) {
                        specialistReplies += worker.name to res.text
                    }
                }

                // Step 3: Manager AI synthesis (or direct answer if Manager is the only AI)
                if (manager != null && (participants.isEmpty() || (room.autoSynthesize && specialistReplies.isNotEmpty()))) {
                    synthesizeWithManagerInternal(manager)
                }
            } finally {
                _isGroupBusy.value = false
            }
        }
    }

    fun synthesizeNow() {
        val managerId = _state.value.groupRoom.managerAccountId ?: return
        val manager = _state.value.apiAccounts.firstOrNull { it.id == managerId } ?: return
        if (_isGroupBusy.value) return
        viewModelScope.launch {
            _isGroupBusy.value = true
            try {
                synthesizeWithManagerInternal(manager)
            } finally {
                _isGroupBusy.value = false
            }
        }
    }

    private suspend fun synthesizeWithManagerInternal(manager: ApiAccount) {
        val transcript = buildTranscript(_state.value.groupRoom.messages.takeLast(20))
        val prompt = buildString {
            append("Review the full team discussion below. Resolve any contradictions, filter out fluff, ")
            append("and deliver one clear, actionable final verdict for the user.

")
            append(transcript)
        }
        val res = apiClient.sendChat(
            account = manager,
            messages = listOf(ChatTurn("user", prompt)),
            overrideSystemPrompt = "You are the Manager AI synthesizing specialist responses into one direct final answer."
        )
        appendGroupMessage(
            GroupMessage(
                senderName = "${manager.name} [Manager Verdict]",
                senderAccountId = manager.id,
                isManager = true,
                content = res.text,
                error = res.error,
                latencyMs = res.latencyMs
            )
        )
    }

    private fun appendGroupMessage(msg: GroupMessage) {
        updateAndSave { current ->
            val updated = (current.groupRoom.messages + msg).takeLast(120)
            current.copy(groupRoom = current.groupRoom.copy(messages = updated))
        }
    }

    private fun buildTranscript(messages: List<GroupMessage>): String {
        return messages.joinToString("

") { m ->
            val body = m.error?.let { "[Error: $it]" } ?: m.content
            "${m.senderName}:
$body"
        }
    }

    // --- Encrypted Local Backup ---

    fun createBackupBytes(passphrase: String): ByteArray {
        return vault.exportEncryptedBackup(_state.value, passphrase)
    }

    fun restoreBackupBytes(bytes: ByteArray, passphrase: String): Result<Unit> {
        return runCatching {
            val restored = vault.importEncryptedBackup(bytes, passphrase)
            vault.saveState(restored)
            _state.value = restored
            _activeWebAccountId.value = restored.webAccounts.firstOrNull()?.id
            _selectedBroadcastIds.value = restored.apiAccounts.map { it.id }.toSet()
            _isLocked.value = false
            _statusBanner.value = "Encrypted backup restored"
        }
    }
}
