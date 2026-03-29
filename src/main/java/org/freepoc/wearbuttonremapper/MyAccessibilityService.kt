package org.freepoc.wearbuttonremapper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Galaxy Watch 8 (SM-L320) — Back Button Remapper
 *
 *   1 tap        → Back
 *   2 taps       → Google Wallet (Fast Pay)
 *   Long press   → 3 vibraciones cortas + Power dialog (al SOLTAR el botón)
 */
class MyAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "GW8_Remap"

        private const val DOUBLE_TAP_TIMEOUT_MS = 350L
        private const val LONG_PRESS_MS = 500L

        private const val WALLET_PKG = "com.google.android.apps.walletnfcrel"
        private const val ACTION_FAST_PAY    = "com.google.android.clockwork.home.pay.FAST_PAY"
        private const val ACTION_WALLET      = "com.google.commerce.tapandpay.wear.cardlist.WALLET_LAUNCHER"
        private const val ACTION_TAP_AND_PAY = "com.google.commerce.tapandpay.android.cardlist.START_ANDROID_PAY"
        private const val ACTIVITY_FAST_PAY  = "com.google.commerce.tapandpay.android.wearable.cardlist.WearPayActivity"
        private const val ACTIVITY_CARD_LIST = "com.google.commerce.tapandpay.wear.cardlist.WalletThemedWearCardListActivity"

        private val BACK_KEYS = setOf(
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_STEM_PRIMARY,
            KeyEvent.KEYCODE_STEM_1,
        )

        const val ACTION_SETTINGS_CHANGED = "org.freepoc.wearbuttonremapper.SETTINGS_CHANGED"
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var vibrator: Vibrator

    private var tapCount = 0
    private var longPressTriggered = false

    private val commitSingleTapRunnable = Runnable {
        if (tapCount == 1) {
            Log.d(TAG, "→ Single tap: BACK")
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
        resetState()
    }

    // Long press: al llegar a 500ms disparamos la vibración de feedback
    // pero el power dialog lo ejecutamos en el ACTION_UP para que el panel quede abierto
    private val longPressRunnable = Runnable {
        longPressTriggered = true
        Log.d(TAG, "Long press alcanzado — vibrando, esperando ACTION_UP para abrir panel")
        vibrateTriple()
    }

    private val settingsReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {}
    }

    override fun onServiceConnected() {
        serviceInfo = serviceInfo.apply {
            eventTypes = 0
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            notificationTimeout = 0L
            flags = AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        }
        vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator
        registerReceiver(
            settingsReceiver,
            IntentFilter(ACTION_SETTINGS_CHANGED),
            Context.RECEIVER_NOT_EXPORTED
        )
        Log.d(TAG, "✅ GW8 Back Button Remapper conectado")
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        try { unregisterReceiver(settingsReceiver) } catch (_: Exception) {}
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit
    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (!pm.isInteractive) return false
        if (event.keyCode !in BACK_KEYS) return false

        return when (event.action) {
            KeyEvent.ACTION_DOWN -> onBackDown()
            KeyEvent.ACTION_UP   -> onBackUp()
            else                 -> false
        }
    }

    private fun onBackDown(): Boolean {
        if (tapCount == 1) handler.removeCallbacks(commitSingleTapRunnable)
        longPressTriggered = false
        handler.removeCallbacks(longPressRunnable)
        handler.postDelayed(longPressRunnable, LONG_PRESS_MS)
        return true
    }

    private fun onBackUp(): Boolean {
        handler.removeCallbacks(longPressRunnable)

        if (longPressTriggered) {
            // El botón se soltó DESPUÉS del long press threshold
            // → ahora sí abrimos el panel (el botón ya está liberado, el panel quedará abierto)
            Log.d(TAG, "→ Long press confirmado en UP: POWER DIALOG")
            performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
            longPressTriggered = false
            resetState()
            return true
        }

        // Tap normal
        tapCount++

        when (tapCount) {
            1 -> {
                handler.removeCallbacks(commitSingleTapRunnable)
                handler.postDelayed(commitSingleTapRunnable, DOUBLE_TAP_TIMEOUT_MS)
            }
            2 -> {
                handler.removeCallbacks(commitSingleTapRunnable)
                Log.d(TAG, "→ Double tap: WALLET")
                launchWallet()
                resetState()
            }
        }
        return true
    }

    /**
     * 3 pulsos muy cortos — feedback táctil al activar el long press.
     * Patrón: [espera=0, vibra=40ms, pausa=50ms, vibra=40ms, pausa=50ms, vibra=40ms]
     */
    private fun vibrateTriple() {
        if (!::vibrator.isInitialized) return
        val pattern = longArrayOf(0, 40, 50, 40, 50, 40)
        vibrator.vibrate(
            VibrationEffect.createWaveform(pattern, -1)  // -1 = no repeat
        )
    }

    private fun launchWallet() {
        val attempts = listOf(
            Intent(ACTION_FAST_PAY).apply {
                setClassName(WALLET_PKG, ACTIVITY_FAST_PAY)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            },
            Intent(ACTION_WALLET).apply {
                setClassName(WALLET_PKG, ACTIVITY_CARD_LIST)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            },
            Intent(ACTION_TAP_AND_PAY).apply {
                setClassName(WALLET_PKG, ACTIVITY_CARD_LIST)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            },
            packageManager.getLaunchIntentForPackage(WALLET_PKG)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            }
        )

        for (intent in attempts) {
            if (intent == null) continue
            try {
                startActivity(intent)
                Log.d(TAG, "✅ Wallet abierto: ${intent.action}")
                return
            } catch (e: Exception) {
                Log.d(TAG, "Intent falló (${intent.action}): ${e.message}")
            }
        }

        Log.w(TAG, "⚠️ Wallet no disponible — ejecutando BACK")
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    private fun resetState() {
        tapCount = 0
        longPressTriggered = false
    }
}
