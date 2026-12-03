package com.example.aiautoreply

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object GeminiHelper {

    suspend fun generateReply(
        apiKey: String,
        systemInstruction: String,
        senderName: String,
        incomingMessage: String
    ): String? = withContext(Dispatchers.IO) {
        try {
            val endpoint =
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
            val url = URL(endpoint)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                doOutput = true
                connectTimeout = 15000
                readTimeout = 15000
            }

            val sysInstructionObj = JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            }

            val promptText = "Sender Name: $senderName\nMessage: $incomingMessage\n\nReply directly as the user (no quotes, no explanations):"
            val contentsArray = JSONArray().put(
                JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().put(JSONObject().put("text", promptText)))
                }
            )

            val genConfig = JSONObject().apply {
                put("temperature", 0.7)
                put("maxOutputTokens", 150)
            }

            val requestBody = JSONObject().apply {
                put("system_instruction", sysInstructionObj)
                put("contents", contentsArray)
                put("generationConfig", genConfig)
            }

            OutputStreamWriter(connection.outputStream, "UTF-8").use { writer ->
                writer.write(requestBody.toString())
                writer.flush()
            }

            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val responseText = connection.inputStream.bufferedReader().use { it.readText() }
                val jsonResponse = JSONObject(responseText)
                val candidates = jsonResponse.optJSONArray("candidates")
                if (candidates != null && candidates.length() > 0) {
                    val content = candidates.getJSONObject(0).getJSONObject("content")
                    val parts = content.getJSONArray("parts")
                    return@withContext parts.getJSONObject(0).getString("text").trim()
                }
            }
            null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
