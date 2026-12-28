package my.sjam.kotabharu

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log

import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent

class GeofenceReceiver : BroadcastReceiver() {

    companion object {

        const val CHANNEL_ID = "SJAM_ARRIVAL"

        const val CHANNEL_NAME =
            "Notifikasi Ketibaan Ambulans"

        const val NOTIFICATION_ID = 2026

        const val TAG = "SJAM_NOTIFICATION"

    }

    override fun onReceive(
        context: Context,
        intent: Intent
    ) {

        // TERIMA ISYARAT GEOFENCE

        val event =
            GeofencingEvent.fromIntent(intent)
                ?: return

        // SEMAK RALAT GPS

        if (event.hasError()) {

            Log.e(
                TAG,
                "Ralat GPS: \${event.errorCode}"
            )

            return

        }

        // PASTIKAN LOKASI SJAM

        val validGeofence =
            event.triggeringGeofences?.any {

                it.requestId ==
                    GeofenceManager.GEOFENCE_ID

            } == true

        if (!validGeofence) return

        // BACA STATUS PERJALANAN

        val preferences =
            context.getSharedPreferences(
                GeofenceManager.PREFS,
                Context.MODE_PRIVATE
            )

        val active =
            preferences.getBoolean(
                "active",
                false
            )

        val hasExited =
            preferences.getBoolean(
                "hasExited",
                false
            )

        val notified =
            preferences.getBoolean(
                "notified",
                false
            )

        val plate =
            preferences.getString(
                "plate",
                null
            ) ?: return

        val tripId =
            preferences.getString(
                "tripId",
                null
            ) ?: return

        // JANGAN HANTAR NOTIFIKASI
        // JIKA TIADA PERJALANAN AKTIF

        if (!active || tripId.isBlank()) return

        when (event.geofenceTransition) {

            // AMBULANS KELUAR DARI PEJABAT

            Geofence.GEOFENCE_TRANSITION_EXIT -> {

                preferences.edit()

                    .putBoolean(
                        "hasExited",
                        true
                    )

                    .apply()

                Log.d(
                    TAG,
                    "Ambulans telah keluar kawasan pejabat."
                )

            }

            // AMBULANS KEMBALI KE PEJABAT

            Geofence.GEOFENCE_TRANSITION_ENTER -> {

                // PASTIKAN AMBULANS PERNAH KELUAR

                if (!hasExited) return

                // ELAKKAN NOTIFIKASI BERULANG

                if (notified) return

                val sent =
                    showArrivalNotification(
                        context,
                        plate,
                        tripId
                    )

                if (sent) {

                    preferences.edit()

                        .putBoolean(
                            "notified",
                            true
                        )

                        .apply()

                    Log.d(
                        TAG,
                        "Notifikasi ketibaan dihantar."
                    )

                }

            }

        }

    }

    // =====================================
    // PAPARKAN NOTIFIKASI TELEFON
    // =====================================

    private fun showArrivalNotification(

        context: Context,

        plate: String,

        tripId: String

    ): Boolean {

        // SEMAK KEBENARAN NOTIFIKASI

        if (Build.VERSION.SDK_INT >= 33) {

            if (

                ContextCompat.checkSelfPermission(

                    context,

                    Manifest.permission.POST_NOTIFICATIONS

                ) != PackageManager.PERMISSION_GRANTED

            ) {

                Log.w(
                    TAG,
                    "Kebenaran notifikasi belum diberikan."
                )

                return false

            }

        }

        val manager =
            context.getSystemService(

                Context.NOTIFICATION_SERVICE

            ) as NotificationManager

        if (!manager.areNotificationsEnabled()) {

            return false

        }

        // BUNYI NOTIFIKASI

        val soundUri =

            RingtoneManager.getDefaultUri(

                RingtoneManager.TYPE_NOTIFICATION

            )

        val audioAttributes =

            AudioAttributes.Builder()

                .setUsage(
                    AudioAttributes.USAGE_NOTIFICATION
                )

                .setContentType(
                    AudioAttributes.CONTENT_TYPE_SONIFICATION
                )

                .build()

        // SALURAN NOTIFIKASI SJAM

        val channel = NotificationChannel(

            CHANNEL_ID,

            CHANNEL_NAME,

            NotificationManager.IMPORTANCE_HIGH

        ).apply {

            description =
                "Peringatan apabila ambulans kembali ke pejabat SJAM."

            enableVibration(true)

            vibrationPattern = longArrayOf(

                0,

                500,

                250,

                500,

                250,

                500

            )

            setSound(

                soundUri,

                audioAttributes

            )

        }

        manager.createNotificationChannel(channel)

        if (
            manager.getNotificationChannel(CHANNEL_ID)
                ?.importance == NotificationManager.IMPORTANCE_NONE
        ) {

            return false

        }

        // BUKA APLIKASI APABILA DITEKAN

        val openAppIntent = Intent(

            context,

            MainActivity::class.java

        ).apply {

            flags =

                Intent.FLAG_ACTIVITY_CLEAR_TOP or

                Intent.FLAG_ACTIVITY_SINGLE_TOP

            putExtra(

                "OPEN_TRIP",

                true

            )

            putExtra(

                "TRIP_ID",

                tripId

            )

        }

        val pendingIntent = PendingIntent.getActivity(

            context,

            2026,

            openAppIntent,

            PendingIntent.FLAG_UPDATE_CURRENT or

            PendingIntent.FLAG_IMMUTABLE

        )

        // TAJUK NOTIFIKASI

        val title =

            "🚑 SJAM • $plate"

        // MESEJ NOTIFIKASI

        val message =

            "Anda telah memasuki kawasan pejabat SJAM. " +

            "Selepas meletakkan kenderaan, sila lengkapkan " +

            "bacaan meter terkini dan tamatkan rekod perjalanan."

        // BINA NOTIFIKASI

        val notification =

            NotificationCompat.Builder(

                context,

                CHANNEL_ID

            )

                .setSmallIcon(

                    android.R.drawable.ic_dialog_map

                )

                .setContentTitle(title)

                .setContentText(

                    "Sila lengkapkan rekod perjalanan."

                )

                .setStyle(

                    NotificationCompat.BigTextStyle()

                        .bigText(message)

                )

                .setPriority(

                    NotificationCompat.PRIORITY_HIGH

                )

                .setCategory(

                    NotificationCompat.CATEGORY_REMINDER

                )

                .setVisibility(

                    NotificationCompat.VISIBILITY_PRIVATE

                )

                .setContentIntent(pendingIntent)

                .setAutoCancel(true)

                .setOnlyAlertOnce(true)

                .addAction(

                    android.R.drawable.ic_menu_edit,

                    "LENGKAPKAN REKOD",

                    pendingIntent

                )

                .build()

        // HANTAR NOTIFIKASI

        return try {

            manager.notify(

                NOTIFICATION_ID,

                notification

            )

            true

        } catch (error: SecurityException) {

            Log.e(

                TAG,

                "Notifikasi tidak dibenarkan.",

                error

            )

            false

        }

    }

}
