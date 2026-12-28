package my.sjam.kotabharu

import android.Manifest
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
