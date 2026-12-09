package com.devraj.pricedropdiary.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.devraj.pricedropdiary.MainActivity
import com.devraj.pricedropdiary.R
import com.devraj.pricedropdiary.data.model.BuySignal
import com.devraj.pricedropdiary.ui.components.formatMoney

/** Local (on-device) buy-now notification. No server, no network. */
class BuyNotifier(private val context: Context) {

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = context.getString(R.string.channel_desc) }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /** @return true if the notification was posted. */
    @SuppressLint("MissingPermission") // checked in canNotify()
    fun notify(signal: BuySignal): Boolean {
        if (!canNotify()) return false
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_price)
            .setContentTitle("Buy now: ${signal.productName}")
            .setContentText("${formatMoney(signal.price)} at ${signal.storeName} (${signal.reason})")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // one notification per product/store pair; a newer deal replaces the old one
        val id = (signal.productId * 1000 + signal.storeId).toInt()
        NotificationManagerCompat.from(context).notify(id, notification)
        return true
    }

    companion object {
        const val CHANNEL_ID = "buy_now_alerts"
    }
}
