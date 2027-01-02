package com.example.data

import android.util.Base64
import com.example.domain.AiCallingProvider
import com.example.domain.FeeCallAdapter
import com.example.domain.FeeReminder
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

// Never log, persist or include credentials in the URI. Settings are scoped to the open sheet.
internal class ByopFeeCallAdapter(
    private val provider: AiCallingProvider,
    private val credential: String,
    private val agent: String,
    private val caller: String,
    private val account: String = "",
    private val workspace: String = "",
    private val connectionId: String = "",
    private val version: Int = 0
) : FeeCallAdapter {
    private fun validId(v: String) = v.matches(Regex("[a-zA-Z0-9_-]{1,128}"))

    val configured: Boolean get() {
        if (!validId(agent) || !credential.matches(Regex("[!-~]{1,512}"))) return false
        val number = caller.matches(Regex("[+]?[0-9]{8,15}"))
        return when (provider) {
            AiCallingProvider.SARVAM_AI -> number && validId(account) && validId(workspace) &&
                validId(connectionId) && version > 0
            AiCallingProvider.BOLNA -> caller.isBlank() || number
            AiCallingProvider.EXOTEL_BYO -> number && validId(account) &&
                credential.substringBefore(':').isNotBlank() && credential.substringAfter(':', "").isNotBlank()
            else -> false
        }
    }

    override suspend fun request(reminder: FeeReminder, maxSeconds: Int): Boolean = withContext(Dispatchers.IO) {
        val phone = reminder.recipient ?: return@withContext false
        if (!configured || !reminder.complete || maxSeconds !in 60..120) return@withContext false
        val variables = JSONObject()
            .put("reminder_script", reminder.cloudScript())
            .put("max_seconds", maxSeconds)
            .put("language", if (reminder.hindi) "hi" else "en")
        try {
            when (provider) {
                AiCallingProvider.SARVAM_AI -> {
                    val link = JSONObject().put("connection_id", connectionId).put("agent_phone_number", caller)
                    val config = JSONObject().put("app_id", agent).put("app_version", version)
                        .put("connection_config", link).put("agent_variables", variables)
                    val body = JSONObject().put("app_config", config)
                        .put("user_config", JSONObject().put("user_phone_number", phone))
                    post("https://apps.sarvam.ai/api/outbounds/v1/orgs/$account/workspaces/$workspace/outbounds",
                        "X-API-Key", credential, body.toString(), "attempt_id")
                }
                AiCallingProvider.BOLNA -> {
                    val body = JSONObject().put("agent_id", agent)
                        .put("recipient_phone_number", phone).put("user_data", variables)
                    if (caller.isNotBlank()) body.put("from_phone_number", caller)
                    post("https://api.bolna.ai/call", "Authorization", "Bearer $credential",
                        body.toString(), "execution_id")
                }
                AiCallingProvider.EXOTEL_BYO -> {
                    val data = mapOf("From" to phone, "CallerId" to caller,
                        "Url" to "https://my.exotel.com/$account/exoml/start_voice/$agent",
                        "TimeLimit" to maxSeconds.toString(), "CustomField" to variables.toString())
                    val encoded = data.entries.joinToString("&") { (key, value) ->
                        key + "=" + URLEncoder.encode(value, "UTF-8")
                    }
                    val token = Base64.encodeToString(credential.toByteArray(), Base64.NO_WRAP)
                    post("https://api.in.exotel.com/v1/Accounts/$account/Calls/connect.json",
                        "Authorization", "Basic $token", encoded, "Sid", form = true)
                }
                else -> false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A timeout is ambiguous. Do not retry or announce a successful call.
            false
        }
    }

    private fun post(url: String, header: String, auth: String, body: String, id: String, form: Boolean = false): Boolean {
        val client = URL(url).openConnection() as HttpsURLConnection
        try {
            client.connectTimeout = 10000
            client.readTimeout = 15000
            client.instanceFollowRedirects = false
            client.useCaches = false
            client.requestMethod = "POST"
            client.doOutput = true
            client.setRequestProperty(header, auth)
            client.setRequestProperty("Accept", "application/json")
            client.setRequestProperty("Content-Type", if (form) "application/x-www-form-urlencoded" else "application/json")
            val bytes = body.toByteArray()
            client.setFixedLengthStreamingMode(bytes.size)
            client.outputStream.use { it.write(bytes) }
            if (client.responseCode !in 200..299) return false
            val response = JSONObject(client.inputStream.bufferedReader().use { it.readText() })
            val result = if (form) response.optJSONObject("Call") ?: return false else response
            return !result.isNull(id) && result.optString(id).isNotBlank()
        } finally {
            client.disconnect()
        }
    }
}
