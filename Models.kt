package com.aideck.mobile.data

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class ApiProtocol(val label: String, val defaultBaseUrl: String, val defaultModel: String) {
    OPENAI_COMPATIBLE("OpenAI / Compatible", "https://api.openai.com/v1", "gpt-4o-mini"),
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1", "google/gemini-2.5-flash"),
    GEMINI("Google Gemini API", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-flash"),
    ANTHROPIC("Anthropic Claude", "https://api.anthropic.com/v1", "claude-3-7-sonnet-latest"),
    DEEPSEEK("DeepSeek API", "https://api.deepseek.com/v1", "deepseek-chat"),
    GROK("xAI Grok", "https://api.x.ai/v1", "grok-3-mini")
}

@Serializable
enum class ProxyType(val label: String, val scheme: String) {
    NONE("Direct (No Proxy)", ""),
    HTTP("HTTP", "http"),
    HTTPS("HTTPS", "https"),
    SOCKS5("SOCKS5", "socks5")
}

@Serializable
data class ProxySettings(
    val type: ProxyType = ProxyType.NONE,
    val host: String = "",
    val port: Int = 8080,
    val username: String = "",
    val password: String = ""
) {
    val isEnabled: Boolean
        get() = type != ProxyType.NONE && host.isNotBlank() && port in 1..65535

    fun toWebViewRule(): String {
        val cleanHost = host.trim()
        return "${type.scheme}://$cleanHost:$port"
    }

    fun summary(): String {
        return if (!isEnabled) "Direct" else "${type.label} ${host.trim()}:$port"
    }
}

@Serializable
data class WebAccount(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val provider: String,
    val url: String,
    val category: String = "General",
    val profileName: String = "p_${UUID.randomUUID().toString().replace("-", "").take(12)}",
    val desktopMode: Boolean = false,
    val proxy: ProxySettings = ProxySettings()
)

@Serializable
data class ApiAccount(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val protocol: ApiProtocol = ApiProtocol.GEMINI,
    val baseUrl: String = protocol.defaultBaseUrl,
    val apiKey: String = "",
    val model: String = protocol.defaultModel,
    val systemPrompt: String = "",
    val category: String = "General",
    val proxy: ProxySettings = ProxySettings()
)

@Serializable
data class BroadcastReply(
    val accountId: String,
    val accountName: String,
    val model: String,
    val content: String = "",
    val error: String? = null,
    val latencyMs: Long = 0L,
    val isLoading: Boolean = false
)

@Serializable
data class BroadcastRun(
    val id: String = UUID.randomUUID().toString(),
    val prompt: String,
    val timestamp: Long = System.currentTimeMillis(),
    val replies: List<BroadcastReply> = emptyList()
)

@Serializable
data class GroupMessage(
    val id: String = UUID.randomUUID().toString(),
    val senderName: String,
    val senderAccountId: String? = null,
    val isUser: Boolean = false,
    val isManager: Boolean = false,
    val content: String,
    val error: String? = null,
    val latencyMs: Long = 0L,
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class GroupRoom(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "AI Room",
    val participantIds: List<String> = emptyList(),
    val managerAccountId: String? = null,
    val autoSynthesize: Boolean = true,
    val messages: List<GroupMessage> = emptyList()
)

@Serializable
data class SecurityConfig(
    val pinEnabled: Boolean = false,
    val pinSaltBase64: String = "",
    val pinHashBase64: String = "",
    val autoLockOnBackground: Boolean = true
)

@Serializable
data class AppVaultState(
    val webAccounts: List<WebAccount> = defaultWebAccounts(),
    val apiAccounts: List<ApiAccount> = emptyList(),
    val broadcastHistory: List<BroadcastRun> = emptyList(),
    val groupRoom: GroupRoom = GroupRoom(),
    val security: SecurityConfig = SecurityConfig(),
    val darkTheme: Boolean = true
)

data class WebPreset(
    val provider: String,
    val defaultName: String,
    val url: String
)

val WEB_PRESETS = listOf(
    WebPreset("Muse", "Muse Main", "https://muse.ai"),
    WebPreset("ChatGPT", "ChatGPT #1", "https://chatgpt.com"),
    WebPreset("Gemini", "Gemini #1", "https://gemini.google.com"),
    WebPreset("Claude", "Claude #1", "https://claude.ai"),
    WebPreset("DeepSeek", "DeepSeek #1", "https://chat.deepseek.com"),
    WebPreset("Grok", "Grok #1", "https://grok.com"),
    WebPreset("Perplexity", "Perplexity #1", "https://www.perplexity.ai"),
    WebPreset("Custom", "Custom Web AI", "https://")
)

fun defaultWebAccounts(): List<WebAccount> = listOf(
    WebAccount(
        id = "default_chatgpt",
        name = "ChatGPT #1",
        provider = "ChatGPT",
        url = "https://chatgpt.com",
        category = "Daily",
        profileName = "p_chatgpt_1"
    ),
    WebAccount(
        id = "default_claude",
        name = "Claude #1",
        provider = "Claude",
        url = "https://claude.ai",
        category = "Daily",
        profileName = "p_claude_1"
    ),
    WebAccount(
        id = "default_deepseek",
        name = "DeepSeek #1",
        provider = "DeepSeek",
        url = "https://chat.deepseek.com",
        category = "Daily",
        profileName = "p_deepseek_1"
    )
)
