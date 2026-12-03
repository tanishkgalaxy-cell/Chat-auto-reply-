package com.example.aiautoreply

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.*
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

class AutoReplyService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val lastProcessedMessages = ConcurrentHashMap<String, String>()
    private val lastSentReplies = ConcurrentHashMap<String, String>()

    private val supportedPackages = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.instagram.android",
        "org.telegram.messenger",
        "com.facebook.orca"
    )

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val packageName = sbn.packageName ?: return

        if (packageName !in supportedPackages) return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val prefs = getSharedPreferences("AIAutoReplyPrefs", Context.MODE_PRIVATE)
        val isEnabled = prefs.getBoolean("is_enabled", false)
        val apiKey = prefs.getString("api_key", "")?.trim() ?: ""

        if (!isEnabled || apiKey.isEmpty()) return

        val extras = notification.extras ?: return

        val isGroup = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)
        if (isGroup) return

        val senderName = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: return
        val messageText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: return

        if (senderName.equals("You", ignoreCase = true) || senderName == "आप") return
        if (messageText.isEmpty()) return

        val chatKey = "$packageName:$senderName"
        if (lastSentReplies[chatKey] == messageText) return
        if (lastProcessedMessages[chatKey] == messageText) return

        val replyPair = findReplyAction(notification) ?: return
        val (action, remoteInput) = replyPair

        lastProcessedMessages[chatKey] = messageText

        val systemInstruction = getInstructionForSender(prefs, senderName)

        serviceScope.launch {
            delay(5000L)

            if (!prefs.getBoolean("is_enabled", false)) return@launch

            val aiReply = GeminiHelper.generateReply(
                apiKey = apiKey,
                systemInstruction = systemInstruction,
                senderName = senderName,
                incomingMessage = messageText
            )

            if (!aiReply.isNullOrBlank()) {
                lastSentReplies[chatKey] = aiReply
                sendDirectReply(action, remoteInput, aiReply)
            }
        }
    }

    private fun getInstructionForSender(
        prefs: android.content.SharedPreferences,
        senderName: String
    ): String {
        val defaultInstruction = prefs.getString(
            "default_instruction",
            "तुम मेरी तरफ से बात कर रहे हो। सामने वाले की भाषा (Hindi/Hinglish/English) में छोटा, नेचुरल और इंसान जैसा जवाब दो।"
        ) ?: ""

        val rulesJsonStr = prefs.getString("contact_rules", "{}") ?: "{}"
        return try {
            val rulesJson = JSONObject(rulesJsonStr)
            val keys = rulesJson.keys()
            while (keys.hasNext()) {
                val contactKey = keys.next()
                if (senderName.contains(contactKey, ignoreCase = true)) {
                    val customRule = rulesJson.getString(contactKey)
                    return "$defaultInstruction\n\nखास निर्देश ($senderName के लिए): $customRule"
                }
            }
            defaultInstruction
        } catch (e: Exception) {
            defaultInstruction
        }
    }

    private fun findReplyAction(notification: Notification): Pair<Notification.Action, RemoteInput>? {
        val actions = notification.actions ?: return null
        for (action in actions) {
            val remoteInputs = action.remoteInputs ?: continue
            for (remoteInput in remoteInputs) {
                if (remoteInput.allowFreeFormInput) {
                    return Pair(action, remoteInput)
                }
            }
        }
        return null
    }

    private fun sendDirectReply(
        action: Notification.Action,
        remoteInput: RemoteInput,
        replyText: String
    ) {
        try {
            val intent = Intent()
            val bundle = Bundle().apply {
                putCharSequence(remoteInput.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, bundle)
            action.actionIntent.send(this, 0, intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
