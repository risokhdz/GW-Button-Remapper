package org.freepoc.wearbuttonremapper

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import androidx.activity.ComponentActivity

/**
 * Galaxy Watch 8 (SM-L320) — Back Button Remapper
 *
 * The mapping is fixed — no configuration needed:
 *   • 1 tap         → Back
 *   • 2 taps        → Google Wallet
 *   • Long press    → Power dialog
 *
 * This Activity only serves as an onboarding screen to enable the
 * Accessibility Service. Once enabled, the user never needs to open it again.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<Button>(R.id.btn_accessibility_settings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    override fun onResume() {
        super.onResume()
        updateServiceStatus()
    }

    private fun updateServiceStatus() {
        val tv = findViewById<TextView>(R.id.tv_service_status)
        val serviceId = "$packageName/${MyAccessibilityService::class.java.name}"
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )?.contains(serviceId) == true

        tv.text = if (enabled) "✅ Active — Ready to use" else "⚠️ Tap below to enable"
        tv.setTextColor(if (enabled) 0xFF4CAF50.toInt() else 0xFFFF9800.toInt())
    }
}
