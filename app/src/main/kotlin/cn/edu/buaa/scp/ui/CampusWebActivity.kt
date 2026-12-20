package cn.edu.buaa.scp.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import cn.edu.buaa.scp.R
import cn.edu.buaa.scp.ScpApp
import cn.edu.buaa.scp.databinding.ActivityRechargeBinding
import cn.edu.buaa.scp.net.CampusNavigation
import cn.edu.buaa.scp.net.CampusService
import cn.edu.buaa.scp.net.CasAuth
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** 复用官方网页容器。预约、购票、支付只由用户在校方页面发起。 */
class CampusWebActivity : AppCompatActivity() {
    private lateinit var binding: ActivityRechargeBinding
    private lateinit var service: CampusService
    private lateinit var navigation: CampusNavigation
    private var clearSession: (() -> Unit)? = null
    private var failed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = ScpApp.get(this)
        val target = CampusService.fromName(intent.getStringExtra(EXTRA_SERVICE))
        if (target == null || !app.hasSession() || app.demoMode) {
            finish()
            return
        }
        service = target
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            setupScreen()
            val web = binding.webView
            WebViewCompat.setProfile(web, "campus")
            val isolated = WebViewCompat.getProfile(web)
            val storage = isolated.webStorage
            val cookies = isolated.cookieManager
            clearSession = {
                cookies.removeAllCookies(null)
                storage.deleteAllData()
            }
            configure(web)
            // 上次进程可能被系统终止。先清掉校园服务专用存储，再写入当前的主机限定凭据。
            storage.deleteAllData()
            prepareSession(cookies, app.session?.castgc.orEmpty())
        } else {
            // 旧 WebView 无法隔离登录态，交给浏览器独立登录，不传递 Cookie。
            openExternal(Uri.parse(service.url))
            finish()
        }
    }

    private fun setupScreen() {
        if (!service.isPublic) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        binding = ActivityRechargeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            Ui.applyToolbarTopInset(binding.toolbar, bars.top)
            root.setPadding(bars.left, 0, bars.right, maxOf(bars.bottom, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom))
            insets
        }
        binding.toolbar.title = service.title
        binding.toolbar.setNavigationOnClickListener {
            if (service == CampusService.GUIDE) onBackPressedDispatcher.onBackPressed() else finish()
        }
        if (service == CampusService.GUIDE) {
            binding.toolbar.menu.add("在浏览器中查看原文").apply {
                setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
                setOnMenuItemClickListener {
                    val url = binding.webView.url?.takeIf { it.startsWith("https://xyy.buaa.edu.cn/") }
                    openExternal(Uri.parse(url ?: service.url))
                    true
                }
            }
        }
        binding.toolbar.setOnMenuItemClickListener {
            if (service == CampusService.GUIDE && !failed) binding.webView.reload() else loadEntry()
            true
        }
        binding.btnStateAction.setOnClickListener { loadEntry() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!failed && binding.webView.canGoBack()) binding.webView.goBack() else finish()
            }
        })
    }

    private fun prepareSession(cookies: CookieManager, ticket: String) {
        binding.toolbar.menu.findItem(R.id.action_reload).isEnabled = false
        cookies.removeAllCookies {
            if (isFinishing || isDestroyed) return@removeAllCookies
            if (service.isPublic || ticket.isEmpty()) {
                loadEntry()
            } else {
                cookies.setCookie("https://${CasAuth.SSO_HOST}/", "CASTGC=$ticket; Path=/; Secure; HttpOnly") {
                    if (!isFinishing && !isDestroyed) loadEntry()
                }
            }
        }
    }

    private fun loadEntry() {
        navigation = CampusNavigation(service)
        failed = false
        binding.toolbar.menu.findItem(R.id.action_reload).isEnabled = true
        binding.progress.visibility = View.VISIBLE
        binding.stateBox.visibility = View.GONE
        binding.webView.loadUrl(service.entryUrl)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure(web: WebView) {
        val guide = if (service == CampusService.GUIDE) {
            assets.open("hospital-guide.js").bufferedReader().use { it.readText() }
        } else null
        with(web.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_NO_CACHE
            useWideViewPort = true
            loadWithOverviewMode = guide == null
            builtInZoomControls = true
            displayZoomControls = false
        }
        web.webChromeClient = WebChromeClient()
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                if (CampusService.isSchoolPage(uri.toString())) return false
                if (!request.isForMainFrame) return true
                navigation.secureRedirect(uri.toString(), request.method)?.let { secure ->
                    view.loadUrl(secure)
                    return true
                }
                when (uri.scheme) {
                    "weixin", "alipays", "https" -> {
                        val destination = when (uri.scheme) {
                            "weixin" -> "微信"
                            "alipays" -> "支付宝"
                            else -> uri.host ?: return true
                        }
                        MaterialAlertDialogBuilder(this@CampusWebActivity)
                            .setTitle("前往$destination？")
                            .setNegativeButton("取消", null)
                            .setPositiveButton("打开") { _, _ -> openExternal(uri) }.show()
                    }
                    else -> showError("此链接无法安全打开")
                }
                return true
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                binding.progress.visibility = View.VISIBLE
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                if (failed) return
                navigation.redirect(url)?.let { target ->
                    view.post { if (!isDestroyed && !isFinishing && view.url == url) view.loadUrl(target) }
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                binding.progress.visibility = View.GONE
                if (failed || view.url != url) return
                if (guide != null && url.startsWith("https://xyy.buaa.edu.cn/")) {
                    view.evaluateJavascript(guide, null)
                }
                navigation.queryScript(url)?.let { script ->
                    view.evaluateJavascript(script) { result ->
                        if (result != "true" && !isFinishing && !isDestroyed) {
                            Toast.makeText(this@CampusWebActivity, "请在校车页面选择出发站并查询", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) showError("无法连接${service.title}，请检查网络后重试")
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, error: WebResourceResponse) {
                if (request.isForMainFrame) showError("${service.title}页面暂时无法访问（HTTP ${error.statusCode}）")
            }
        }
    }

    private fun showError(message: String) {
        failed = true
        binding.progress.visibility = View.GONE
        binding.tvState.text = message
        binding.btnStateAction.text = "重新打开入口"
        binding.btnStateAction.visibility = View.VISIBLE
        binding.stateBox.visibility = View.VISIBLE
    }

    private fun openExternal(uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
        when (uri.scheme) {
            "weixin" -> intent.setPackage("com.tencent.mm")
            "alipays" -> intent.setPackage("com.eg.android.AlipayGphone")
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "未找到可打开此链接的应用", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        clearSession?.let { clear ->
            val web = binding.webView
            web.stopLoading()
            (web.parent as? ViewGroup)?.removeView(web)
            web.destroy()
            clear()
        }
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_SERVICE = "campus_service"

        fun intent(context: Context, service: CampusService): Intent =
            Intent(context, CampusWebActivity::class.java).putExtra(EXTRA_SERVICE, service.name)
    }
}
