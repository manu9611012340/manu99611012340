package com.example.util

import android.Manifest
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
import com.example.MainActivity
import com.example.R
import com.example.data.model.Booking
import com.example.data.model.BookingStatus

object BookingNotificationHelper {
  const val CHANNEL_ID = "quickserve_booking_updates"

  fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val channel = NotificationChannel(
        CHANNEL_ID,
        "Booking Confirmations & Updates",
        NotificationManager.IMPORTANCE_HIGH
      ).apply {
        description = "Real-time notifications when service providers confirm or reject bookings"
      }
      manager.createNotificationChannel(channel)
    }
  }

  fun notifyBookingStatusChanged(context: Context, booking: Booking) {
    ensureChannel(context)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }

    val parsed = booking.parsedStatus
    val title = when (parsed) {
      BookingStatus.CONFIRMED -> "Booking Confirmed: ${booking.serviceName}"
      BookingStatus.REJECTED -> "Booking Declined: ${booking.serviceName}"
      BookingStatus.CANCELLED -> "Booking Cancelled: ${booking.serviceName}"
      BookingStatus.PENDING -> "Booking Submitted: ${booking.serviceName}"
    }
    val body = buildString {
      append("Ref ${booking.bookingCode} is now ${parsed.displayLabel}.")
      if (!booking.providerResponseNote.isNullOrBlank()) {
        append(" Note: ${booking.providerResponseNote}")
      }
    }

    val openIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pendingIntent = PendingIntent.getActivity(
      context,
      booking.id.hashCode(),
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setAutoCancel(true)
      .setContentIntent(pendingIntent)
      .build()

    try {
      NotificationManagerCompat.from(context).notify(booking.id.hashCode(), notification)
    } catch (_: SecurityException) {
      // Handled gracefully if permission was revoked
    }
  }
}
