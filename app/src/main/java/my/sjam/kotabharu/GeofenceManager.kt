package my.sjam.kotabharu

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log

import androidx.core.content.ContextCompat

import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices

class GeofenceManager(context: Context) {

    private val appContext = context.applicationContext

    // LOKASI PEJABAT SJAM

    companion object {

        const val LATITUDE = 6.0975625

        const val LONGITUDE = 102.2465625

        const val RADIUS = 100f

        const val GEOFENCE_ID = "SJAM_OFFICE"

        const val PREFS = "SJAM_GEOFENCE"

        const val TAG = "SJAM_GPS"

    }

    // SAMBUNGAN GOOGLE LOCATION SERVICES

    private val geofencingClient =
        LocationServices.getGeofencingClient(appContext)

    // SIMPAN STATUS PERJALANAN

    private val preferences =
        appContext.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        )

    // PENERIMA ISYARAT GPS

    private val geofencePendingIntent: PendingIntent
        by lazy {

            val intent = Intent(
                appContext,
                GeofenceReceiver::class.java
            )

            val flags =
                PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= 31) {
                    PendingIntent.FLAG_MUTABLE
                } else {
                    0
                }

            PendingIntent.getBroadcast(
                appContext,
                1001,
                intent,
                flags
            )

        }

    // SEMAK KEBENARAN GPS

    fun hasPermissions(): Boolean {

        val fineLocation =
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        val backgroundLocation =
            if (Build.VERSION.SDK_INT >= 29) {

                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.ACCESS_BACKGROUND_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

            } else {

                true

            }

        return fineLocation && backgroundLocation

    }

    // MULAKAN PEMANTAUAN PERJALANAN

    @SuppressLint("MissingPermission")
    fun startMonitoring(
        tripId: String,
        plate: String,
        onResult: (Boolean, String) -> Unit
    ) {

        if (!hasPermissions()) {

            onResult(
                false,
                "Sila benarkan lokasi sepanjang masa."
            )

            return

        }

        if (tripId.isBlank() || plate.isBlank()) {

            onResult(
                false,
                "Maklumat perjalanan tidak lengkap."
            )

            return

        }

        val existingTrip =
            preferences.getString("tripId", null)

        if (existingTrip != null &&
            existingTrip != tripId) {

            onResult(
                false,
                "Perjalanan lain masih aktif."
            )

            return

        }

        // TETAPKAN KAWASAN 100 METER

        val geofence = Geofence.Builder()

            .setRequestId(GEOFENCE_ID)

            .setCircularRegion(
                LATITUDE,
                LONGITUDE,
                RADIUS
            )

            .setExpirationDuration(
                Geofence.NEVER_EXPIRE
            )

            .setTransitionTypes(

                Geofence.GEOFENCE_TRANSITION_ENTER or

                Geofence.GEOFENCE_TRANSITION_EXIT

            )

            .build()

        // KESAN KELUAR DAN MASUK KAWASAN

        val request = GeofencingRequest.Builder()

            .setInitialTrigger(
                GeofencingRequest.INITIAL_TRIGGER_EXIT
            )

            .addGeofence(geofence)

            .build()

        // SIMPAN STATUS TANPA MENYIMPAN
        // LOKASI PERJALANAN STAF

        if (existingTrip == null) {

            preferences.edit()

                .putString("tripId", tripId)

                .putString("plate", plate)

                .putBoolean("active", true)

                .putBoolean("hasExited", false)

                .putBoolean("notified", false)

                .apply()

        }

        // DAFTARKAN GEOFENCE

        geofencingClient.addGeofences(

            request,

            geofencePendingIntent

        ).addOnSuccessListener {

            Log.d(
                TAG,
                "Pemantauan GPS berjaya diaktifkan."
            )

            onResult(
                true,
                "Pemantauan GPS aktif."
            )

        }.addOnFailureListener { error ->

            Log.e(
                TAG,
                "Gagal mengaktifkan GPS.",
                error
            )

            if (existingTrip == null &&
                preferences.getString("tripId", null)
                == tripId) {

                preferences.edit().clear().apply()

            }

            onResult(
                false,
                "Pemantauan GPS gagal diaktifkan."
            )

        }

    }

    // HENTIKAN PEMANTAUAN

    fun stopMonitoring(
        tripId: String,
        onResult: (Boolean, String) -> Unit
    ) {

        val currentTrip =
            preferences.getString("tripId", null)

        if (currentTrip != tripId) {

            onResult(
                false,
                "ID perjalanan tidak sepadan."
            )

            return

        }

        preferences.edit()
            .putBoolean("active", false)
            .apply()

        geofencingClient.removeGeofences(

            geofencePendingIntent

        ).addOnSuccessListener {

            if (preferences.getString("tripId", null)
                == tripId) {

                preferences.edit().clear().apply()

            }

            Log.d(
                TAG,
                "Pemantauan GPS dihentikan."
            )

            onResult(
                true,
                "Pemantauan GPS dihentikan."
            )

        }.addOnFailureListener { error ->

            Log.e(
                TAG,
                "Gagal membuang geofence.",
                error
            )

            onResult(
                false,
                "Gagal menghentikan geofence. Cuba semula."
            )

        }

    }

}
