package io.github.romulofer.inviscan

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.platform.Notifier
import io.github.romulofer.inviscan.platform.ScanNotice

/** Tocar no aviso abre o scan em [MainActivity]. */
class AndroidNotifier(private val context: Context, private val strings: () -> Strings) : Notifier {
    override fun notify(notice: ScanNotice) {
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName(strings().notificationChannelName).build(),
        )
        val open = PendingIntent.getActivity(
            context,
            notice.scanId.hashCode(),
            Intent(context, MainActivity::class.java).putExtra(EXTRA_SCAN_ID, notice.scanId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(notice.title)
            .setContentText(notice.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notice.text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(notice.scanId, 0, notification)
        } catch (_: SecurityException) {
            // Sem permissão para avisos: o resultado continua na tela de monitores.
        }
    }

    companion object {
        const val EXTRA_SCAN_ID = "scanId"
        private const val CHANNEL = "monitors"
    }
}
