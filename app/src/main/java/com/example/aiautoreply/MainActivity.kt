package com.example.aiautoreply

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val prefs = getSharedPreferences("AIAutoReplyPrefs", Context.MODE_PRIVATE)

        val switchEnable = findViewById<SwitchCompat>(R.id.switchEnable)
        val btnPermission = findViewById<Button>(R.id.btnPermission)
        val etApiKey = findViewById<EditText>(R.id.etApiKey)
        val etDefaultInstruction = findViewById<EditText>(R.id.etDefaultInstruction)
        val btnSaveSettings = findViewById<Button>(R.id.btnSaveSettings)
        val etContactName = findViewById<EditText>(R.id.etContactName)
        val etContactRule = findViewById<EditText>(R.id.etContactRule)
        val btnAddContactRule = findViewById<Button>(R.id.btnAddContactRule)
        val tvSavedRules = findViewById<TextView>(R.id.tvSavedRules)

        switchEnable.isChecked = prefs.getBoolean("is_enabled", false)
        etApiKey.setText(prefs.getString("api_key", ""))
        etDefaultInstruction.setText(
            prefs.getString(
                "default_instruction",
                "तुम मेरी तरफ से बात कर रहे हो। सामने वाले की भाषा (Hinglish/Hindi) में छोटा और नेचुरल जवाब दो।"
            )
        )
        refreshRulesDisplay(prefs, tvSavedRules)

        switchEnable.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("is_enabled", isChecked).apply()
            val status = if (isChecked) "चालू" else "बंद"
            Toast.makeText(this, "AI Auto-Reply $status हो गया", Toast.LENGTH_SHORT).show()
        }

        btnPermission.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        btnSaveSettings.setOnClickListener {
            prefs.edit()
                .putString("api_key", etApiKey.text.toString().trim())
                .putString("default_instruction", etDefaultInstruction.text.toString().trim())
                .apply()
            Toast.makeText(this, "सेटिंग्स सेव हो गईं!", Toast.LENGTH_SHORT).show()
        }

        btnAddContactRule.setOnClickListener {
            val name = etContactName.text.toString().trim()
            val rule = etContactRule.text.toString().trim()
            if (name.isEmpty() || rule.isEmpty()) {
                Toast.makeText(this, "नाम और नियम दोनों भरें", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val rulesJson = JSONObject(prefs.getString("contact_rules", "{}") ?: "{}")
            rulesJson.put(name, rule)
            prefs.edit().putString("contact_rules", rulesJson.toString()).apply()

            etContactName.text.clear()
            etContactRule.text.clear()
            refreshRulesDisplay(prefs, tvSavedRules)
            Toast.makeText(this, "$name के लिए नियम सेव हो गया", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshRulesDisplay(
        prefs: android.content.SharedPreferences,
        tvSavedRules: TextView
    ) {
        val rulesJson = JSONObject(prefs.getString("contact_rules", "{}") ?: "{}")
        if (rulesJson.length() == 0) {
            tvSavedRules.text = "अभी कोई कस्टम कॉन्टैक्ट नियम नहीं जुड़ा है।"
            return
        }
        val builder = StringBuilder("सेव किए गए कस्टम नियम:\n\n")
        val keys = rulesJson.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            builder.append("• $key: ${rulesJson.getString(key)}\n\n")
        }
        tvSavedRules.text = builder.toString()
    }
}
