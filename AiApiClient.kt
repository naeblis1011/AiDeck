package com.aideck.mobile.network

import com.aideck.mobile.data.ApiAccount
import com.aideck.mobile.data.ApiProtocol
import com.aideck.mobile.data.ProxySettings
import com.aideck.mobile.data.ProxyType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.Authenticator
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.util.concurrent.TimeUnit

data class ChatTurn(
    val role: String, // "user" or "assistant"
    val content: String
)

data class ApiCallResult(
    val text: String = "",
    val error: String? = null,
    val latencyMs: Long = 0L
)

class AiApiClient {

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun buildClient(proxySettings: ProxySettings): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)

        if (proxySettings.isEnabled) {
            val javaProxyType = when (proxySettings.type) {
                ProxyType.SOCKS5 -> Proxy.Type.SOCKS
                ProxyType.HTTP, ProxyType.HTTPS -> Proxy.Type.HTTP
                ProxyType.NONE -> Proxy.Type.DIRECT
            }
            val proxy = Proxy(
                javaProxyType,
                InetSocketAddress.createUnresolved(proxySettings.host.trim(), proxySettings.port)
            )
            builder.proxy(proxy)

            if (proxySettings.username.isNotBlank()) {
                if (proxySettings.type == ProxyType.SOCKS5) {
                    Authenticator.setDefault(object : Authenticator() {
                        override fun getPasswordAuthentication(): PasswordAuthentication {
                            return PasswordAuthentication(
                                proxySettings.username,
                                proxySettings.password.toCharArray()
                            )
                        }
                    })
                } else {
                    builder.proxyAuthenticator { _, response ->
                        if (response.request.header("Proxy-Authorization") != null) {
                            null
                        } else {
                            val credential = Credentials.basic(
                                proxySettings.username,
                                proxySettings.password
                            )
                            response.request.newBuilder()
                                .header("Proxy-Authorization", credential)
                                .build()
                        }
                    }
                }
            }
        }
        return builder.build()
    }

    suspend fun sendChat(
        account: ApiAccount,
        messages: List<ChatTurn>,
        overrideSystemPrompt: String? = null
    ): ApiCallResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        if (account.apiKey.isBlank() && !account.baseUrl.contains("localhost") && !account.baseUrl.contains("127.0.0.1")) {
            return@withContext ApiCallResult(error = "API key is missing for ${account.name}")
        }
        try {
            val client = buildClient(account.proxy)
            val system = overrideSystemPrompt?.takeIf { it.isNotBlank() }
                ?: account.systemPrompt.takeIf { it.isNotBlank() }

            val request = when (account.protocol) {
                ApiProtocol.GEMINI -> buildGeminiRequest(account, messages, system)
                ApiProtocol.ANTHROPIC -> buildAnthropicRequest(account, messages, system)
                ApiProtocol.OPENAI_COMPATIBLE,
                ApiProtocol.OPENROUTER,
                ApiProtocol.DEEPSEEK,
                ApiProtocol.GROK -> buildOpenAiRequest(account, messages, system)
            }

            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val elapsed = System.currentTimeMillis() - start
                if (!resp.isSuccessful) {
                    val snippet = extractErrorMessage(body).ifBlank { body.take(300) }
                    return@withContext ApiCallResult(
                        error = "HTTP ${resp.code}: $snippet",
                        latencyMs = elapsed
                    )
                }
                val parsed = when (account.protocol) {
                    ApiProtocol.GEMINI -> parseGeminiResponse(body)
                    ApiProtocol.ANTHROPIC -> parseAnthropicResponse(body)
                    else -> parseOpenAiResponse(body)
                }
                ApiCallResult(text = parsed.trim(), latencyMs = elapsed)
            }
        } catch (e: Exception) {
            ApiCallResult(
                error = e.localizedMessage ?: e.javaClass.simpleName,
                latencyMs = System.currentTimeMillis() - start
            )
        }
    }

    private fun buildOpenAiRequest(
        account: ApiAccount,
        messages: List<ChatTurn>,
        system: String?
    ): Request {
        val base = account.baseUrl.trimEnd('/')
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

        val payload = buildJsonObject {
            put("model", account.model.trim())
            put("messages", buildJsonArray {
                if (!system.isNullOrBlank()) {
                    add(buildJsonObject {
                        put("role", "system")
                        put("content", system)
                    })
                }
                for (turn in messages) {
                    add(buildJsonObject {
                        put("role", turn.role)
                        put("content", turn.content)
                    })
                }
            })
        }

        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMedia))
            .header("Content-Type", "application/json")

        if (account.apiKey.isNotBlank()) {
            req.header("Authorization", "Bearer ${account.apiKey.trim()}")
        }
        if (account.protocol == ApiProtocol.OPENROUTER) {
            req.header("HTTP-Referer", "https://aideck.local")
            req.header("X-Title", "AI Deck Android")
        }
        return req.build()
    }

    private fun buildGeminiRequest(
        account: ApiAccount,
        messages: List<ChatTurn>,
        system: String?
    ): Request {
        val base = account.baseUrl.trimEnd('/')
        val model = account.model.trim().removePrefix("models/")
        val url = "$base/models/$model:generateContent?key=${account.apiKey.trim()}"

        val payload = buildJsonObject {
            if (!system.isNullOrBlank()) {
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", system) })
                    })
                })
            }
            put("contents", buildJsonArray {
                for (turn in messages) {
                    add(buildJsonObject {
                        put("role", if (turn.role == "assistant") "model" else "user")
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", turn.content) })
                        })
                    })
                }
            })
        }

        return Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMedia))
            .header("Content-Type", "application/json")
            .build()
    }

    private fun buildAnthropicRequest(
        account: ApiAccount,
        messages: List<ChatTurn>,
        system: String?
    ): Request {
        val base = account.baseUrl.trimEnd('/')
        val url = if (base.endsWith("/messages")) base else "$base/messages"

        val payload = buildJsonObject {
            put("model", account.model.trim())
            put("max_tokens", 2048)
            if (!system.isNullOrBlank()) {
                put("system", system)
            }
            put("messages", buildJsonArray {
                for (turn in messages) {
                    add(buildJsonObject {
                        put("role", if (turn.role == "assistant") "assistant" else "user")
                        put("content", turn.content)
                    })
                }
            })
        }

        return Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMedia))
            .header("Content-Type", "application/json")
            .header("x-api-key", account.apiKey.trim())
            .header("anthropic-version", "2023-06-01")
            .build()
    }

    private fun parseOpenAiResponse(body: String): String {
        val root = json.parseToJsonElement(body).jsonObject
        val choices = root["choices"]?.jsonArray ?: return body
        val first = choices.firstOrNull()?.jsonObject ?: return body
        val message = first["message"]?.jsonObject
        val content = message?.get("content")
        return when (content) {
            is JsonPrimitive -> content.contentOrNull ?: ""
            is JsonArray -> content.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("")
            else -> ""
        }
    }

    private fun parseGeminiResponse(body: String): String {
        val root = json.parseToJsonElement(body).jsonObject
        val candidates = root["candidates"]?.jsonArray ?: return body
        val parts = candidates.firstOrNull()?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray ?: return ""
        return parts.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("")
    }

    private fun parseAnthropicResponse(body: String): String {
        val root = json.parseToJsonElement(body).jsonObject
        val content = root["content"]?.jsonArray ?: return body
        return content.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("")
    }

    private fun extractErrorMessage(body: String): String {
        return try {
            val root = json.parseToJsonElement(body).jsonObject
            val err = root["error"]
            when (err) {
                is JsonObject -> err["message"]?.jsonPrimitive?.contentOrNull ?: body.take(240)
                is JsonPrimitive -> err.contentOrNull ?: body.take(240)
                else -> root["message"]?.jsonPrimitive?.contentOrNull ?: body.take(240)
            }
        } catch (_: Exception) {
            body.take(240)
        }
    }
}
