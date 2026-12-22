package com.silentchaos.holdon.safety

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

/**
 * The last step of an escalation: hands the composed alert to the user's own
 * messaging app.
 *
 * Why this exists at all — HoldOn deliberately does **not** hold `SEND_SMS`.
 * That is a Play-restricted permission needing its own review, and an app that
 * can send SMS silently is an app that can be made to send SMS silently. The
 * cost is honest and visible: an escalation ends with the user pressing send, so
 * if the phone is in a pocket, nobody is contacted. The notification, the history
 * and this screen all say so rather than implying otherwise.
 *
 * The dispatch step is isolated here on purpose: swapping in a direct sender
 * later (if the restricted-permission review is ever worth it) touches this file
 * and nothing else.
 */
class SendAlertActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        lifecycleScope.launch {
            val repository = SafetyRepository(applicationContext)
            val settings = repository.current()
            val contacts = repository.currentContacts()

            if (contacts.isEmpty()) {
                toast("No trusted contact to alert")
                CheckInNotifier.cancelEscalation(applicationContext)
                finish()
                return@launch
            }

            val location =
                if (settings.shareLocationInAlerts) SafetyLocation.lastKnown(applicationContext)
                else null
            val session = repository.currentSession()

            // Prefer the message composed when the alert was raised: it was
            // written with the fix from that moment, which is the one that
            // matters, not wherever the phone has drifted to since.
            val held = repository.currentPendingAlert()?.message
            val message = held ?: AlertComposer.compose(
                AlertComposer.AlertInput(
                    displayName = settings.displayName,
                    reason = session?.checkInReason ?: CheckInReason.MANUAL_TEST,
                    locationText = SafetyLocation.describe(location),
                    locationLink = if (settings.shareLocationInAlerts)
                        SafetyLocation.mapsLink(location) else "",
                    timeText = SafetyLocation.formatTime(System.currentTimeMillis()),
                    userTriggered = session?.escalatedAt != 0L && session?.answeredAt == 0L
                )
            )

            val handedOff = openComposer(contacts, message)
            CheckInManager.recordHandoff(applicationContext, contacts, handedOff)
            if (handedOff) {
                // Handed to a messaging app. Stop nudging -- but note this is
                // still not proof anything was delivered, and nothing in the
                // app says otherwise.
                DeliveryManager.handedOff(applicationContext)
            }
            CheckInNotifier.cancelEscalation(applicationContext)

            if (!handedOff) toast("No messaging app found. Try calling instead.")
            finish()
        }
    }

    /**
     * `ACTION_SENDTO` with an `smsto:` URI needs no permission. Multiple
     * recipients are separated by `;`, which most messaging apps honour; if one
     * doesn't, the user still sees the message and can pick recipients.
     */
    private fun openComposer(contacts: List<TrustedContact>, message: String): Boolean {
        val recipients = contacts.joinToString(";") { it.phoneNumber }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$recipients")).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }
}
