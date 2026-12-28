package my.sjam.kotabharu

import android.Manifest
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

private var pendingTripId: String? = null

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
            (sourceOrigin.port != -1 &&
             sourceOrigin.port != 443)
        ) {

            return@addWebMessageListener

        }

        val currentUrl =
            Uri.parse(view.url ?: "")

        if (!isTrustedPage(currentUrl)) {

            return@addWebMessageListener

        }

        if (
            message.type !=
            WebMessageCompat.TYPE_STRING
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

            val action =
                json.optString("action")

            val tripId =
                json.optString("tripId")

            val plate =
                json.optString("plate")

            // HANTAR JAWAPAN KEPADA HTML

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

                // SEMAK STATUS GPS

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

                // MULAKAN PEMANTAUAN GPS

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

                }

                // HENTIKAN PEMANTAUAN GPS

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

                // SEMAK NOTIFIKASI YANG DITEKAN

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
// KETIKA APLIKASI SUDAH DIBUKA
// =====================================

override fun onNewIntent(intent: Intent) {

    super.onNewIntent(intent)

    setIntent(intent)

    handleArrivalIntent(intent)

}

    // URL RASMI SISTEM SJAM

    private val websiteUrl =
        "https://sjamkotabharu-hq.github.io/SISTEM-E-BUKULOG-AMBULANS/"

    private val websiteHost =
        "sjamkotabharu-hq.github.io"

    private val websitePath =
        "/SISTEM-E-BUKULOG-AMBULANS/"

    // PERMINTAAN GPS

    private var gpsCallback:
        GeolocationPermissions.Callback? = null

    private var gpsOrigin: String? = null

    private var requestingLocation = false

    // SEMAK URL SISTEM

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

    // SEMAK KEBENARAN GPS TEPAT

    private fun hasLocationPermission(): Boolean {

        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    }

    // JAWAPAN PERMINTAAN GPS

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

    // MINTA KEBENARAN LOKASI ANDROID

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

    // HALAMAN UTAMA APLIKASI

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

        // ELAKKAN PAPARAN BERTINDIH
        // DENGAN STATUS BAR TELEFON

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

        // TETAPAN WEBVIEW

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

        // KAWAL PAUTAN DALAM APLIKASI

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

        // KEBENARAN GPS UNTUK SISTEM SJAM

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

        // AKTIFKAN KOMUNIKASI HTML DAN ANDROID

setupSjamBridge()

// SEMAK JIKA APLIKASI DIBUKA
// MELALUI NOTIFIKASI

handleArrivalIntent(intent)

// BUKA SISTEM E-BUKU LOG

        if (
            savedInstanceState == null ||
            webView.restoreState(savedInstanceState) == null
        ) {

            webView.loadUrl(websiteUrl)

        }

        // BUTANG BACK TELEFON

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

    // SIMPAN KEADAAN PAPARAN

    override fun onSaveInstanceState(
        outState: Bundle
    ) {

        webView.saveState(outState)

        super.onSaveInstanceState(outState)

    }

    override fun onResume() {

        super.onResume()

        webView.onResume()

    }

    override fun
