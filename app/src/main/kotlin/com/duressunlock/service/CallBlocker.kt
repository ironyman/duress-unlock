package com.duressunlock.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.duressunlock.Prefs

/**
 * Rejects incoming calls while the decoy is up, so a real call screen never sits hidden
 * under it with the ringtone giving the game away. The caller gets the usual
 * "busy"/voicemail and the owner gets a normal missed-call entry later.
 *
 * Two layers:
 *  1. [DecoyCallScreeningService], when this app holds the call screening role: the call is
 *     rejected before it rings at all. Android only asks the screening app about numbers
 *     that are NOT in the contacts.
 *  2. A call-state listener that ends any call that starts ringing anyway (contacts, or no
 *     screening role) with TelecomManager.endCall(). There may be a split second of ring.
 */
object CallBlocker {
    private const val TAG = "CallBlocker"

    @Volatile
    var active = false
        private set

    private var callback: Any? = null   // TelephonyCallback or PhoneStateListener
    private val main = Handler(Looper.getMainLooper())

    fun shouldBlock(ctx: Context) = active && Prefs(ctx).blockCalls

    fun canEndCalls(ctx: Context) = granted(ctx, Manifest.permission.ANSWER_PHONE_CALLS)
    fun canWatchCalls(ctx: Context) = granted(ctx, Manifest.permission.READ_PHONE_STATE)

    fun isScreeningApp(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val rm = ctx.getSystemService(RoleManager::class.java) ?: return false
        return rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
    }

    private fun granted(ctx: Context, p: String) =
        ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    /** Decoy shown. */
    fun start(ctx: Context) {
        active = true
        if (!Prefs(ctx).blockCalls) return
        val app = ctx.applicationContext
        val tm = app.getSystemService(TelephonyManager::class.java) ?: return
        // If a call is already ringing as the decoy opens, end it now.
        @Suppress("DEPRECATION")
        runCatching { if (tm.callState == TelephonyManager.CALL_STATE_RINGING) endRinging(app) }
        if (callback != null) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (!canWatchCalls(app)) return
                val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) {
                        if (state == TelephonyManager.CALL_STATE_RINGING) endRinging(app)
                    }
                }
                tm.registerTelephonyCallback(app.mainExecutor, cb)
                callback = cb
            } else {
                @Suppress("DEPRECATION")
                val l = object : PhoneStateListener() {   // created on the main thread: callbacks come there
                    @Deprecated("Deprecated in Java")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                        if (state == TelephonyManager.CALL_STATE_RINGING) endRinging(app)
                    }
                }
                @Suppress("DEPRECATION")
                tm.listen(l, PhoneStateListener.LISTEN_CALL_STATE)
                callback = l
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not watch call state", t)
        }
    }

    /** Decoy gone. */
    fun stop(ctx: Context) {
        active = false
        val tm = ctx.applicationContext.getSystemService(TelephonyManager::class.java) ?: return
        when (val cb = callback) {
            is TelephonyCallback -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) runCatching { tm.unregisterTelephonyCallback(cb) }
            is PhoneStateListener -> @Suppress("DEPRECATION") runCatching { tm.listen(cb, PhoneStateListener.LISTEN_NONE) }
        }
        callback = null
    }

    @SuppressLint("MissingPermission")
    private fun endRinging(ctx: Context) {
        if (!shouldBlock(ctx) || !canEndCalls(ctx)) return
        val telecom = ctx.getSystemService(TelecomManager::class.java) ?: return
        @Suppress("DEPRECATION")
        val ok = runCatching { telecom.endCall() }.onFailure { Log.w(TAG, "endCall failed", it) }.getOrDefault(false)
        Log.i(TAG, "Rejected ringing call while decoy is up: $ok")
        // Some devices report RINGING before the call is fully set up; try once more.
        if (!ok) main.postDelayed({ @Suppress("DEPRECATION") runCatching { if (shouldBlock(ctx)) telecom.endCall() } }, 300)
    }
}

/** Rejects calls (before they ring) while the decoy is up. Needs the call screening role. */
class DecoyCallScreeningService : CallScreeningService() {
    override fun onScreenCall(details: Call.Details) {
        val incoming = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            details.callDirection == Call.Details.DIRECTION_INCOMING
        val response = if (incoming && CallBlocker.shouldBlock(this)) {
            Log.i("CallBlocker", "Screening: rejecting call while decoy is up")
            CallResponse.Builder()
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSkipCallLog(false)        // the owner still sees it as a missed call later
                .setSkipNotification(false)
                .build()
        } else {
            CallResponse.Builder().build()
        }
        respondToCall(details, response)
    }
}
