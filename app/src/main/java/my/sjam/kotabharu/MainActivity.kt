
package my.sjam.kotabharu

import android.Manifest
import android.os.Build
import android.provider.Settings
import androidx.appcompat.app.AlertDialog
import android.content.Intent
import android.app.NotificationManager
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebMessageCompat
import org.json.JSONObject
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    // =====================================
    // PENGURUS GPS SJAM
    // =====================================

    private val geofenceManager by lazy {
        GeofenceManager(applicationContext)
    }

    private var gpsBusy = false

    // =====================================
    // URL RASMI SISTEM SJAM
    // =====================================

    private val websiteUrl =
        "https://sjamkotabharu-hq.github.io/SISTEM-E-BUKULOG-AMBULANS/"

    private val websiteHost =
        "sjamkotabharu-hq.github.io"

    private val websitePath =
        "/SISTEM-E-BUKULOG-AMBULANS/"

    // =====================================
    // KEBENARAN GPS DAN NOTIFIKASI
    // =====================================

    private var permissionResult:
        ((Boolean, String) -> Unit)? = null

    private var permissionTripId: String? = null

    private var permissionDialog: AlertDialog? = null

    private var pendingTripId: String? = null

    private var gpsCallback:
        GeolocationPermissions.Callback? = null

    private var gpsOrigin: String? = null

    private var requestingLocation = false

    // =====================================
    // SEMAK KEBENARAN LOKASI TEPAT
    // =====================================

    private fun sjamHasFineLocation(): Boolean {

        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    }

    // =====================================
    // SEMAK GPS LATAR BELAKANG
    // =====================================

    private fun sjamHasBackgroundLocation(): Boolean {

        if (Build.VERSION.SDK_INT < 29) {
            return true
        }

        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    }

    // =====================================
    // SEMAK KEBENARAN NOTIFIKASI
    // =====================================

    private fun sjamHasNotificationPermission(): Boolean {

        if (Build.VERSION.SDK_INT >= 33) {

            if (
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }

        }

        val manager = getSystemService(
            NOTIFICATION_SERVICE
        ) as NotificationManager

        if (!manager.areNotificationsEnabled()) {
            return false
        }

        val channel = manager.getNotificationChannel(
            GeofenceReceiver.CHANNEL_ID
        )

        return channel == null ||
            channel.importance != NotificationManager.IMPORTANCE_NONE

    }

    // =====================================
    // TAMATKAN PERMINTAAN KEBENARAN
    // =====================================

    private fun finishSjamPermission(
        success: Boolean,
        message: String
    ) {

        val callback = permissionResult

        permissionResult = null
        permissionTripId = null

        permissionDialog?.dismiss()
        permissionDialog = null

        callback?.invoke(success, message)

    }

    // =====================================
    // BUKA TETAPAN APLIKASI
    // =====================================

    private val sjamSettingsLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) {

            if (permissionResult != null) {

                if (!sjamHasFineLocation()) {

                    finishSjamPermission(
                        false,
                        "Lokasi tepat belum dibenarkan."
                    )

                } else if (!sjamHasBackgroundLocation()) {

                    finishSjamPermission(
                        false,
                        "Lokasi sepanjang masa belum dibenarkan."
                    )

                } else {

                    requestSjamNotification()

                }

            }

        }

    // =====================================
    // SEMAK TETAPAN NOTIFIKASI
    // =====================================

    private val sjamNotificationSettingsLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) {

            if (permissionResult != null) {

                if (
                    sjamHasFineLocation() &&
                    sjamHasBackgroundLocation() &&
                    sjamHasNotificationPermission()
                ) {

                    finishSjamPermission(
                        true,
                        "Semua kebenaran telah diberikan."
                    )

                } else {

                    finishSjamPermission(
                        false,
                        "Kebenaran GPS atau notifikasi belum lengkap."
                    )

                }

            }

        }

    // =====================================
    // PAPAR PENERANGAN GPS LATAR BELAKANG
    // =====================================

    private fun showSjamLocationSettings() {

        if (permissionResult == null) return

        permissionDialog = AlertDialog.Builder(this)

            .setTitle("📍 Kebenaran Lokasi SJAM")

            .setMessage(
                "Untuk menerima peringatan ketibaan, " +
                "aplikasi memerlukan lokasi tepat " +
                "semasa perjalanan aktif, termasuk " +
                "ketika skrin telefon terkunci.\n\n" +

                "Sila pilih:\n\n" +

                "1. Permissions / Kebenaran\n" +
                "2. Location / Lokasi\n" +
                "3. Allow all the time\n" +
                "4. Aktifkan Precise Location\n\n" +

                "Kemudian kembali ke aplikasi SJAM.\n\n" +

                "Pemantauan digunakan untuk mengesan " +
                "ketibaan di pejabat. Laluan GPS " +
                "tidak disimpan dalam Firebase."
            )

            .setPositiveButton("BUKA TETAPAN") { _, _ ->

                val settingsIntent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                )

                try {

                    sjamSettingsLauncher.launch(settingsIntent)

                } catch (e: Exception) {

                    finishSjamPermission(
                        false,
                        "Tidak dapat membuka tetapan aplikasi."
                    )

                }

            }

            .setNegativeButton("NANTI") { _, _ ->

                finishSjamPermission(
                    false,
                    "Pemantauan latar belakang belum diaktifkan."
                )

            }

            .setCancelable(false)
            .show()

    }

    // =====================================
    // NOTIFIKASI ANDROID 13 KE ATAS
    // =====================================

    private val sjamNotificationLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            if (permissionResult != null) {

                if (granted && sjamHasNotificationPermission()) {

                    finishSjamPermission(
                        true,
                        "Kebenaran notifikasi diberikan."
                    )

                } else {

                    showSjamNotificationSettings()

                }

            }

        }

    // =====================================
    // PAPAR TETAPAN NOTIFIKASI
    // =====================================

    private fun showSjamNotificationSettings() {

        if (permissionResult == null) return

        permissionDialog = AlertDialog.Builder(this)

            .setTitle("🔔 Notifikasi SJAM")

            .setMessage(
                "Sila benarkan notifikasi supaya " +
                "anda menerima peringatan apabila " +
                "ambulans kembali ke pejabat SJAM.\n\n" +
                "Aktifkan notifikasi, bunyi dan getaran."
            )

            .setPositiveButton("BUKA TETAPAN") { _, _ ->

                val settingsIntent = Intent(
                    Settings.ACTION_APP_NOTIFICATION_SETTINGS
                ).apply {

                    putExtra(
                        Settings.EXTRA_APP_PACKAGE,
                        packageName
                    )

                }

                try {

                    sjamNotificationSettingsLauncher.launch(
                        settingsIntent
                    )

                } catch (e: Exception) {

                    finishSjamPermission(
                        false,
                        "Tidak dapat membuka tetapan notifikasi."
                    )

                }

            }

            .setNegativeButton("NANTI") { _, _ ->

                finishSjamPermission(
                    false,
                    "Notifikasi belum dibenarkan."
                )

            }

            .setCancelable(false)
            .show()

    }

    // =====================================
    // SEMAK DAN MINTA NOTIFIKASI
    // =====================================

    private fun requestSjamNotification() {

        if (permissionResult == null) return

        if (sjamHasNotificationPermission()) {

            finishSjamPermission(
                true,
                "Semua kebenaran telah diberikan."
            )

            return

        }

        if (
            Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {

            sjamNotificationLauncher.launch(
                Manifest.permission.POST_NOTIFICATIONS
            )

        } else {

            showSjamNotificationSettings()

        }

    }

    // =====================================
    // GPS LATAR BELAKANG ANDROID 10
    // =====================================

    private val sjamBackgroundLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            if (permissionResult != null) {

                if (granted) {

                    requestSjamNotification()

                } else {

                    showSjamLocationSettings()

                }

            }

        }

    // =====================================
    // SEMAK GPS SEPANJANG MASA
    // =====================================

    private fun requestSjamBackgroundLocation() {

        if (permissionResult == null) return

        if (sjamHasBackgroundLocation()) {

            requestSjamNotification()

            return

        }

        if (Build.VERSION.SDK_INT == 29) {

            sjamBackgroundLauncher.launch(
                Manifest.permission.ACCESS_BACKGROUND_LOCATION
            )

        } else {

            showSjamLocationSettings()

        }

    }

    // =====================================
    // MINTA LOKASI TEPAT
    // =====================================

    private val sjamFineLocationLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {

            if (permissionResult != null) {

                if (sjamHasFineLocation()) {

                    requestSjamBackgroundLocation()

                } else {

                    showSjamLocationSettings()

                }

            }

        }

    // =====================================
    // FUNGSI UTAMA KEBENARAN ANDROID
    // =====================================

    private fun requestSjamPermissions(
        tripId: String,
        result: (Boolean, String) -> Unit
    ) {

        if (permissionResult != null) {

            result(
                false,
                "Permintaan kebenaran sedang diproses."
            )

            return

        }

        permissionResult = result
        permissionTripId = tripId

        if (sjamHasFineLocation()) {

            requestSjamBackgroundLocation()

            return

        }

        permissionDialog = AlertDialog.Builder(this)

            .setTitle("📍 GPS E-Buku Log SJAM")

            .setMessage(
                "Aplikasi menggunakan lokasi telefon " +
                "untuk mengesan apabila ambulans " +
                "kembali dalam lingkungan 100 meter " +
                "dari pejabat SJAM.\n\n" +

                "Lokasi latar belakang diperlukan " +
                "untuk peringatan apabila aplikasi " +
                "tidak dipaparkan.\n\n" +

                "Sila benarkan lokasi tepat."
            )

            .setPositiveButton("TERUSKAN") { _, _ ->

                sjamFineLocationLauncher.launch(

                    arrayOf(
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    )

                )

            }

            .setNegativeButton("NANTI") { _, _ ->

                finishSjamPermission(
                    false,
                    "Kebenaran lokasi belum diberikan."
                )

            }

            .setCancelable(false)
            .show()

    }

    // =====================================
    // SEMAK KESELAMATAN URL SJAM
    // =====================================

    private fun isTrustedPage(uri: Uri): Boolean {

        return uri.scheme == "https" &&
            uri.host == websiteHost &&
            (uri.port == -1 || uri.port == 443) &&
            uri.userInfo == null &&
            (
                uri.encodedPath == websitePath ||
                uri.encodedPath == websitePath + "index.html"
            )

    }

    // =====================================
    // SAMBUNGAN HTML DENGAN ANDROID
    // =====================================

    private fun setupSjamBridge() {

        if (!WebViewFeature.isFeatureSupported(
                WebViewFeature.WEB_MESSAGE_LISTENER
            )
        ) {

            Toast.makeText(
                this,
                "Sila kemas kini Android System WebView.",
                Toast.LENGTH_LONG
            ).show()

            return

        }

        val allowedOrigins = setOf(
            "https://sjamkotabharu-hq.github.io"
        )

        WebViewCompat.addWebMessageListener(

            webView,
            "SJAMAndroid",
            allowedOrigins

        ) { view, message, sourceOrigin,
            isMainFrame, replyProxy ->

            // HANYA BENARKAN LAMAN UTAMA SJAM

            if (!isMainFrame) {
                return@addWebMessageListener
            }

            if (
                sourceOrigin.scheme != "https" ||
                sourceOrigin.host != websiteHost ||
                (
                    sourceOrigin.port != -1 &&
                    sourceOrigin.port != 443
                )
            ) {
                return@addWebMessageListener
            }

            val currentUrl =
                Uri.parse(view.url ?: "")

            if (!isTrustedPage(currentUrl)) {
                return@addWebMessageListener
            }

            if (
                message.type != WebMessageCompat.TYPE_STRING
            ) {
                return@addWebMessageListener
            }

            val rawMessage =
                message.data ?: return@addWebMessageListener

            if (rawMessage.length > 2048) {
                return@addWebMessageListener
            }

            try {

                val json = JSONObject(rawMessage)

                val action = json.optString("action")
                val tripId = json.optString("tripId")
                val plate = json.optString("plate")

                fun reply(
                    success: Boolean,
                    text: String
                ) {

                    val response = JSONObject()

                    response.put("action", action)
                    response.put("success", success)
                    response.put("message", text)
                    response.put("tripId", tripId)

                    runCatching {

                        replyProxy.postMessage(
                            response.toString()
                        )

                    }

                }

                when (action) {

                    // =========================
                    // SEMAK STATUS GPS
                    // =========================

                    "CHECK_GPS" -> {

                        val permitted =
                            geofenceManager.hasPermissions()

                        reply(

                            permitted,

                            if (permitted)
                                "Kebenaran GPS tersedia."
                            else
                                "Kebenaran GPS belum lengkap."

                        )

                    }

                    // =========================
                    // MULAKAN PEMANTAUAN GPS
                    // =========================

                    "START_GPS" -> {

                        if (
                            tripId.isBlank() ||
                            tripId.length > 128 ||
                            !plate.matches(
                                Regex("[A-Z0-9 -]{1,64}")
                            )
                        ) {

                            reply(
                                false,
                                "Maklumat perjalanan tidak sah."
                            )

                            return@addWebMessageListener

                        }

                        if (gpsBusy) {

                            reply(
                                false,
                                "GPS sedang diproses."
                            )

                            return@addWebMessageListener

                        }

                        gpsBusy = true

                        requestSjamPermissions(
                            tripId
                        ) { allowed, info ->

                            if (!allowed) {

                                gpsBusy = false

                                reply(false, info)

                            } else {

                                try {

                                    geofenceManager.startMonitoring(

                                        tripId,
                                        plate

                                    ) { success, text ->

                                        gpsBusy = false

                                        reply(success, text)

                                        Toast.makeText(
                                            this@MainActivity,
                                            text,
                                            Toast.LENGTH_LONG
                                        ).show()

                                    }

                                } catch (e: Exception) {

                                    gpsBusy = false

                                    reply(
                                        false,
                                        "GPS gagal diaktifkan."
                                    )

                                }

                            }

                        }

                    }

                    // =========================
                    // HENTIKAN PEMANTAUAN GPS
                    // =========================

                    "STOP_GPS" -> {

                        if (
                            tripId.isBlank() ||
                            tripId.length > 128
                        ) {

                            reply(
                                false,
                                "ID perjalanan tidak sah."
                            )

                            return@addWebMessageListener

                        }

                        if (gpsBusy) {

                            reply(
                                false,
                                "GPS sedang diproses."
                            )

                            return@addWebMessageListener

                        }

                        gpsBusy = true

                        geofenceManager.stopMonitoring(

                            tripId

                        ) { success, text ->

                            gpsBusy = false

                            if (success) {

                                val manager =
                                    getSystemService(
                                        NOTIFICATION_SERVICE
                                    ) as NotificationManager

                                manager.cancel(
                                    GeofenceReceiver.NOTIFICATION_ID
                                )

                            }

                            reply(success, text)

                        }

                    }

                    // =========================
                    // SEMAK KLIK NOTIFIKASI
                    // =========================

                    "CHECK_NOTIFICATION" -> {

                        val pending = pendingTripId

                        val response = JSONObject()

                        response.put(
                            "action",
                            "CHECK_NOTIFICATION"
                        )

                        response.put(
                            "success",
                            pending != null
                        )

                        response.put(
                            "tripId",
                            pending ?: ""
                        )

                        replyProxy.postMessage(
                            response.toString()
                        )

                        pendingTripId = null

                    }

                    else -> {

                        reply(
                            false,
                            "Arahan tidak dikenali."
                        )

                    }

                }

            } catch (e: Exception) {

                gpsBusy = false

                Toast.makeText(
                    this@MainActivity,
                    "Ralat komunikasi GPS.",
                    Toast.LENGTH_SHORT
                ).show()

            }

        }

    }

    // =====================================
    // TERIMA KLIK NOTIFIKASI
    // =====================================

    private fun handleArrivalIntent(
        incoming: Intent?
    ) {

        if (
            incoming?.getBooleanExtra(
                "OPEN_TRIP",
                false
            ) != true
        ) {
            return
        }

        val tripId =
            incoming.getStringExtra("TRIP_ID")
                ?: return

        val preferences =
            getSharedPreferences(
                GeofenceManager.PREFS,
                MODE_PRIVATE
            )

        val activeTrip =
            preferences.getString("tripId", null)

        if (
            activeTrip != tripId ||
            !preferences.getBoolean("active", false)
        ) {
            return
        }

        pendingTripId = tripId

        incoming.removeExtra("OPEN_TRIP")
        incoming.removeExtra("TRIP_ID")

        if (
            ::webView.isInitialized &&
            isTrustedPage(
                Uri.parse(webView.url ?: "")
            )
        ) {

            webView.evaluateJavascript(

                """
                window.dispatchEvent(
                    new Event('sjamArrival')
                );
                """.trimIndent(),

                null

            )

        }

    }

    // =====================================
    // APABILA NOTIFIKASI DITEKAN
    // =====================================

    override fun onNewIntent(intent: Intent) {

        super.onNewIntent(intent)

        setIntent(intent)

        handleArrivalIntent(intent)

    }

    // =====================================
    // KEBENARAN GPS WEBVIEW
    // =====================================

    private fun hasLocationPermission(): Boolean {

        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    }

    private fun completeLocationRequest(
        allowed: Boolean
    ) {

        val callback = gpsCallback
        val origin = gpsOrigin

        gpsCallback = null
        gpsOrigin = null

        if (callback != null && origin != null) {

            val currentPage =
                Uri.parse(webView.url ?: "")

            callback.invoke(
                origin,
                allowed && isTrustedPage(currentPage),
                false
            )

        }

    }

    private val locationPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {

            requestingLocation = false

            val granted = hasLocationPermission()

            completeLocationRequest(granted)

            if (!granted) {

                Toast.makeText(
                    this,
                    "Sila benarkan lokasi tepat untuk pengesahan GPS.",
                    Toast.LENGTH_LONG
                ).show()

            }

        }

    // =====================================
    // HALAMAN UTAMA APLIKASI SJAM
    // =====================================

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(
        savedInstanceState: Bundle?
    ) {

        super.onCreate(savedInstanceState)

        val container = FrameLayout(this)

        webView = WebView(this)

        container.addView(

            webView,

            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )

        )

        setContentView(container)

        // =====================================
        // ELAKKAN STATUS BAR BERTINDIH
        // =====================================

        ViewCompat.setOnApplyWindowInsetsListener(
            container
        ) { view, insets ->

            val bars = insets.getInsets(

                WindowInsetsCompat.Type.systemBars() or
                WindowInsetsCompat.Type.displayCutout()

            )

            view.setPadding(
                bars.left,
                bars.top,
                bars.right,
                bars.bottom
            )

            insets

        }

        ViewCompat.requestApplyInsets(container)

        // =====================================
        // TETAPAN WEBVIEW
        // =====================================

        webView.settings.apply {

            javaScriptEnabled = true
            domStorageEnabled = true

            setGeolocationEnabled(true)

            loadWithOverviewMode = true
            useWideViewPort = true

            builtInZoomControls = false
            displayZoomControls = false

            allowFileAccess = false
            allowContentAccess = false

            javaScriptCanOpenWindowsAutomatically = false

        }

        // =====================================
        // KAWAL PAUTAN DALAM APLIKASI
        // =====================================

        webView.webViewClient =
            object : WebViewClient() {

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {

                    if (!request.isForMainFrame) {
                        return false
                    }

                    return !isTrustedPage(request.url)

                }

            }

        // =====================================
        // KEBENARAN GPS SISTEM SJAM
        // =====================================

        webView.webChromeClient =
            object : WebChromeClient() {

                override fun onGeolocationPermissionsShowPrompt(
                    origin: String,
                    callback: GeolocationPermissions.Callback
                ) {

                    val uri = Uri.parse(origin)

                    val currentPage =
                        Uri.parse(webView.url ?: "")

                    if (
                        uri.scheme != "https" ||
                        uri.host != websiteHost ||
                        (uri.port != -1 && uri.port != 443) ||
                        !isTrustedPage(currentPage)
                    ) {

                        callback.invoke(
                            origin,
                            false,
                            false
                        )

                        return

                    }

                    if (hasLocationPermission()) {

                        callback.invoke(
                            origin,
                            true,
                            false
                        )

                    } else {

                        completeLocationRequest(false)

                        gpsOrigin = origin
                        gpsCallback = callback

                        if (!requestingLocation) {

                            requestingLocation = true

                            locationPermissionLauncher.launch(

                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )

                            )

                        }

                    }

                }

                override fun onGeolocationPermissionsHidePrompt() {

                    gpsCallback = null
                    gpsOrigin = null

                }

            }

        // =====================================
        // AKTIFKAN KOMUNIKASI HTML DAN ANDROID
        // =====================================

        setupSjamBridge()

        // SEMAK NOTIFIKASI KETIBAAN

        handleArrivalIntent(intent)

        // BUKA SISTEM E-BUKU LOG

        if (
            savedInstanceState == null ||
            webView.restoreState(savedInstanceState) == null
        ) {

            webView.loadUrl(websiteUrl)

        }

        // =====================================
        // BUTANG BACK TELEFON
        // =====================================

        onBackPressedDispatcher.addCallback(

            this,

            object : OnBackPressedCallback(true) {

                override fun handleOnBackPressed() {

                    if (webView.canGoBack()) {

                        webView.goBack()

                    } else {

                        moveTaskToBack(true)

                    }

                }

            }

        )

    }

    // =====================================
    // SIMPAN KEADAAN PAPARAN
    // =====================================

    override fun onSaveInstanceState(
        outState: Bundle
    ) {

        webView.saveState(outState)

        super.onSaveInstanceState(outState)

    }

    // =====================================
    // SAMBUNG SEMULA APLIKASI
    // =====================================

    override fun onResume() {

        super.onResume()

        webView.onResume()

    }

    // =====================================
    // APLIKASI MASUK LATAR BELAKANG
    // =====================================

    override fun onPause() {

        webView.onPause()

        super.onPause()

    }

}
