package dev.toolkit.core.adb

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import dev.toolkit.R
import dev.toolkit.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The notification that takes the pairing code. Wireless debugging only advertises its pairing
 * port while "Pair device with pairing code" is open, so the user can't come back to Moddeck to
 * type the code; they reply to this notification from over the Settings screen instead.
 */
object PairingNotification {
    private const val CHANNEL = "setup"
    private const val ID = 7001
    const val KEY_CODE = "pairing_code"

    /** Whether the permission is held (Android 13+ asks for it) and notifications aren't switched off. */
    fun canPost(context: Context): Boolean {
        val permitted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val enabled = context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() != false
        return permitted && enabled
    }

    /** Only the runtime permission is missing, so asking for it can help. */
    fun canAsk(context: Context) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    fun askForCode(context: Context, problem: SelfGrant.Problem? = null) {
        val reply = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, PairingCodeReceiver::class.java),
            // Mutable so Android can add the typed text to the intent.
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        val input = RemoteInput.Builder(KEY_CODE).setLabel("6-digit code").build()
        val action = NotificationCompat.Action.Builder(R.drawable.ic_tile_wireless_debugging, "Enter code", reply)
            .addRemoteInput(input)
            .setAllowGeneratedReplies(false)
            .setShowsUserInterface(false)
            .build()
        val title = problem?.title ?: "Enter the Wi-Fi pairing code"
        val text = (problem?.detail?.let { "$it " } ?: "") +
            "In Wireless debugging, tap \"Pair device with pairing code\", then tap Enter code here."
        post(
            context,
            base(context)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .addAction(action)
                .setOngoing(true),
        )
    }

    fun showProgress(context: Context, step: SelfGrant.Step) = post(
        context,
        base(context)
            .setContentTitle("Setting up Moddeck")
            .setContentText(step.label)
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setOnlyAlertOnce(true),
    )

    fun showDone(context: Context) = post(
        context,
        base(context)
            .setContentTitle("Moddeck can now change system settings")
            .setContentText("Setup is done. You can close Wireless debugging.")
            .setAutoCancel(true)
            .setTimeoutAfter(15_000),
    )

    fun showFailed(context: Context, problem: SelfGrant.Problem) = post(
        context,
        base(context)
            .setContentTitle(problem.title)
            .setContentText(problem.detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(problem.detail))
            .setAutoCancel(true),
    )

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(ID)
    }

    private fun base(context: Context): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_tile_wireless_debugging)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
    }

    private fun post(context: Context, builder: NotificationCompat.Builder) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Setup", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Takes the Wi-Fi pairing code while Moddeck grants itself a permission."
            },
        )
        if (canPost(context)) manager.notify(ID, builder.build())
    }
}

/** Receives the code typed into [PairingNotification] and runs the grant. */
class PairingCodeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val code = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(PairingNotification.KEY_CODE)
        val app = context.applicationContext
        val pending = goAsync()
        scope.launch {
            try {
                SelfGrant.submitCode(app, code)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
