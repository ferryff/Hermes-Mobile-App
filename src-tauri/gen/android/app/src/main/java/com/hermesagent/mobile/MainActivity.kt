package com.hermesagent.mobile

import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import io.crates.keyring.Keyring

class MainActivity : TauriActivity() {
  private var diagView: TextView? = null
  private var webView: WebView? = null
  private val diagLines = StringBuilder()
  private var overlayHeaderLogged = false
  private var diagVisible = false
  private var longPressRunnable: Runnable? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    // android-native-keyring-store requires this before its first secure
    // credential operation. Tauri initializes its Rust runtime in super.
    Keyring.initializeNdkContext(applicationContext)
    // Edge-to-edge belongs BEFORE super.onCreate(): the official Tauri template
    // calls it first so the decor/content views are measured with the insets
    // applied. P0b moved it after super, deviating from upstream; restore it.
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    installDiagnosticOverlay()
    installStatusBarLongPressDetector()
    pollWebViewState()
  }

  // wry calls this once the RustWebView exists (before its WebViewClient and
  // content view are attached), so this is the safe place to observe the native
  // WebView without touching Tauri's own client/scheme wiring.
  override fun onWebViewCreate(webView: WebView) {
    super.onWebViewCreate(webView)
    this.webView = webView
    // Opaque orange: distinct from the magenta window background and the app's
    // near-black body. If Ferry sees orange, the WebView is created and laid out
    // but its page never rendered; if he sees magenta, the WebView was never
    // attached; if he sees the dark connect screen, the app rendered.
    webView.setBackgroundColor(Color.rgb(255, 140, 0))
    diag("webview created: class=${webView.javaClass.simpleName}")
  }

  // The WebView is attached via setContentView inside a looper message AFTER
  // onCreate returns, and that call removes every existing content child. This
  // (re)adds the overlay whenever it is missing, so it stays on top of whatever
  // the native layer drew.
  //
  // P1d: the overlay used to span the full width at the TOP and grow with every
  // diagnostic line, its near-opaque background covering the sign-in banner and
  // the Continue/Connect button. Shrink it to a small bottom strip (max 3 lines,
  // small font, semi-transparent) so it never hides the main UI; it stays a plain
  // non-clickable/non-focusable TextView so it never intercepts a tap. The full
  // error chain stays in logcat (HermesDiag).
  //
  // P2: the strip is now HIDDEN by default and only appears after a long press on
  // the status bar area or when a JS / gateway error is detected, so it never
  // overlays the working UI. The text stays current while hidden, so showing it
  // reveals the latest lines instantly.
  private fun installDiagnosticOverlay() {
    val tv = diagView ?: TextView(this).also {
      it.setBackgroundColor(Color.argb(140, 0, 0, 0))
      it.setTextColor(Color.WHITE)
      it.textSize = 10f
      it.maxLines = 3
      it.setPadding(12, 6, 12, 8)
      it.isClickable = false
      it.isFocusable = false
      it.isFocusableInTouchMode = false
      it.visibility = View.GONE
      diagView = it
    }
    if (tv.parent != null) return
    // The strip is a plain, non-clickable, non-focusable TextView: its onTouchEvent
    // returns false for every gesture, so taps fall straight through to the WebView
    // beneath it (the view-level equivalent of a not-touchable window flag).
    val lp = FrameLayout.LayoutParams(
      ViewGroup.LayoutParams.MATCH_PARENT,
      ViewGroup.LayoutParams.WRAP_CONTENT,
      Gravity.BOTTOM
    )
    addContentView(tv, lp)
    if (!overlayHeaderLogged) {
      overlayHeaderLogged = true
      diag("native shell OK: magenta=activity, orange=webview, dark=app")
    }
  }

  private fun showDiagnostics() {
    diagVisible = true
    diagView?.visibility = View.VISIBLE
  }

  private fun hideDiagnostics() {
    diagVisible = false
    diagView?.visibility = View.GONE
  }

  private fun toggleDiagnostics() {
    if (diagVisible) hideDiagnostics() else showDiagnostics()
  }

  /**
   * A long press in the top status-bar strip toggles the diagnostic overlay. The
   * listener is attached to the content view and returns false for EVERY event, so
   * it never consumes a touch: taps, swipes and the long press itself fall through
   * to the WebView beneath. Only the timing of a press that starts in the strip is
   * observed.
   */
  private fun installStatusBarLongPressDetector() {
    val handler = Handler(Looper.getMainLooper())
    val longPressMs = ViewConfiguration.getLongPressTimeout().toLong()
    val content = findViewById<ViewGroup>(android.R.id.content)
    content.setOnTouchListener { _, event ->
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          if (event.y < statusBarHeightPx()) {
            val toggle = Runnable { toggleDiagnostics() }
            longPressRunnable = toggle
            handler.postDelayed(toggle, longPressMs)
          }
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_UP -> {
          longPressRunnable?.let { handler.removeCallbacks(it) }
          longPressRunnable = null
        }
      }
      false
    }
  }

  private fun statusBarHeightPx(): Int {
    val id = resources.getIdentifier("status_bar_height", "dimen", "android")
    val statusBar = if (id > 0) resources.getDimensionPixelSize(id) else 0
    return maxOf(statusBar, (40 * resources.displayMetrics.density).toInt())
  }

  private fun diag(line: String) {
    android.util.Log.i("HermesDiag", line)
    // All view mutation must stay on the main thread; this is also reached from
    // the evaluateJavascript callback, which is not.
    Handler(Looper.getMainLooper()).post {
      diagLines.append(line).append('\n')
      // Keep the strip to the latest few lines so it never grows over the UI.
      diagView?.text = diagLines.toString().trimEnd('\n').lines().takeLast(3).joinToString("\n")
    }
  }

  private fun pollWebViewState() {
    val handler = Handler(Looper.getMainLooper())
    var tick = 0
    val runnable = object : Runnable {
      override fun run() {
        tick++
        installDiagnosticOverlay()
        val wv = webView
        if (wv == null) {
          diag("t=${tick}s webview not created yet")
          handler.postDelayed(this, 1000)
          return
        }
        diag("t=${tick}s url=${wv.url} progress=${wv.progress} h=${wv.contentHeight} shown=${wv.isShown}")
        if (wv.progress >= 100) {
          val pageJs = "JSON.stringify({body:(document.body?document.body.innerText:'').slice(0,120),root:(document.getElementById('root')||{children:[]}).children.length,tau:typeof window.__TAURI_INTERNALS__})"
          // evaluateJavascript runs its callback off the main thread; hop back.
          wv.evaluateJavascript(pageJs) { result ->
            Handler(Looper.getMainLooper()).post { diag("page: $result") }
          }
          // The JS diagnostics captured by index.html (window.onerror,
          // unhandledrejection, console.error, failed script/module loads) live
          // in window.__hermesDiag. The snippet prefixes its JSON with "ERR:" when a
          // real failure was captured (the boot line is always present, so a bare
          // length check would misfire) and "OK:" otherwise; the items are printed
          // so the exact JS error is visible. An ERR: reveals the overlay.
          val diagJs = "(function(){var d=window.__hermesDiag||[];var err=0;for(var i=0;i<d.length;i++){var s=String(d[i]);if(s.indexOf('window.onerror:')===0||s.indexOf('unhandledrejection:')===0||s.indexOf('console.error:')===0||s.indexOf('load failed:')===0){err=1;break;}}return (err?'ERR:':'OK:')+JSON.stringify(d.slice(-12).map(function(s){return String(s).slice(0,2000)}))})()"
          wv.evaluateJavascript(diagJs) { result ->
            Handler(Looper.getMainLooper()).post {
              diag("jsdiag: $result")
              if (result.contains("ERR:")) showDiagnostics()
            }
          }
          // The app's connection failure is a native (Rust reqwest) error shown in
          // the `.notice` banner. Print the banner text in full so the exact URL and
          // the whole reqwest error chain are visible; a non-empty banner ("ERR:")
          // reveals the overlay.
          val noticeJs = "(function(){var s=document.querySelector('.notice span');var t=s?s.innerText:'';return ((t&&t.trim())?'ERR:':'OK:')+JSON.stringify(t)})()"
          wv.evaluateJavascript(noticeJs) { result ->
            Handler(Looper.getMainLooper()).post {
              diag("gw-error: $result")
              if (result.contains("ERR:")) showDiagnostics()
            }
          }
          // The bundle is a deferred classic script, so it (and its errors)
          // runs after onPageFinished. Keep polling a few extra seconds to
          // catch whatever it does.
          if (tick < 12) handler.postDelayed(this, 1000)
          return
        }
        if (tick < 20) handler.postDelayed(this, 1000)
      }
    }
    handler.postDelayed(runnable, 500)
  }
}
