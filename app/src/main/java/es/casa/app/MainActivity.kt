package es.casa.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Casa: abre el panel Homepage del servidor de casa.
 * 1. Prueba si llega al panel (en casa o con Tailscale ya activo).
 * 2. Si no llega, pide a Tailscale que conecte y espera.
 * 3. Abre el panel a pantalla completa. Los enlaces a otros servicios se abren en el navegador.
 */
class MainActivity : Activity() {

    companion object {
        const val PANEL = "http://192.168.1.62:3000"
        const val TAILSCALE = "com.tailscale.ipn"
        const val ESPERA_SEGUNDOS = 20
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var web: WebView
    private lateinit var capa: LinearLayout
    private lateinit var progreso: ProgressBar
    private lateinit var estado: TextView
    private lateinit var botones: LinearLayout
    private var panelCargado = false
    private var comprobando = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        construirPantalla()
        comprobar()
    }

    private fun construirPantalla() {
        val raiz = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#1E2532")) }

        web = WebView(this).apply {
            visibility = View.GONE
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url.toString()
                    if (url.startsWith(PANEL)) return false
                    // Proxmox, Home Assistant, Immich... se abren en el navegador
                    startActivity(Intent(Intent.ACTION_VIEW, request.url))
                    return true
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) {
                        panelCargado = false
                        main.post { comprobar() }
                    }
                }
            }
        }
        raiz.addView(web, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        capa = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }
        progreso = ProgressBar(this)
        estado = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 32)
        }
        botones = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        botones.addView(Button(this).apply {
            text = "Reintentar"
            setOnClickListener { comprobar() }
        })
        botones.addView(Button(this).apply {
            text = "Abrir Tailscale"
            setOnClickListener {
                packageManager.getLaunchIntentForPackage(TAILSCALE)?.let { startActivity(it) }
                    ?: startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("http://192.168.1.61")))
            }
        })
        capa.addView(progreso, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        capa.addView(estado, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        capa.addView(botones, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        raiz.addView(capa, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        setContentView(raiz)
    }

    /** Paso 1: ¿llegamos al panel? */
    private fun comprobar() {
        if (comprobando) return
        comprobando = true
        mostrarCapa("Buscando el servidor de casa…", cargando = true)
        thread {
            val ok = alcanzable()
            main.post {
                comprobando = false
                if (ok) abrirPanel() else conectarTailscale()
            }
        }
    }

    /** Paso 2: fuera de casa, pedir a Tailscale que conecte y esperar. */
    private fun conectarTailscale() {
        if (!tailscaleInstalado()) {
            mostrarCapa("No se llega al servidor y Tailscale no está instalado en este móvil.", cargando = false)
            return
        }
        comprobando = true
        mostrarCapa("Fuera de casa: conectando Tailscale…", cargando = true)
        sendBroadcast(Intent("com.tailscale.ipn.CONNECT_VPN").setClassName(TAILSCALE, "com.tailscale.ipn.IPNReceiver"))
        thread {
            var ok = false
            for (i in 1..ESPERA_SEGUNDOS) {
                Thread.sleep(1000)
                if (alcanzable()) { ok = true; break }
            }
            main.post {
                comprobando = false
                if (ok) abrirPanel()
                else mostrarCapa(
                    "No se pudo conectar con casa.\nAbre Tailscale y comprueba que tiene la sesión iniciada.",
                    cargando = false
                )
            }
        }
    }

    /** Paso 3: mostrar el panel. */
    private fun abrirPanel() {
        capa.visibility = View.GONE
        web.visibility = View.VISIBLE
        if (!panelCargado) {
            panelCargado = true
            web.loadUrl(PANEL)
        }
    }

    private fun mostrarCapa(texto: String, cargando: Boolean) {
        web.visibility = View.GONE
        capa.visibility = View.VISIBLE
        estado.text = texto
        progreso.visibility = if (cargando) View.VISIBLE else View.GONE
        botones.visibility = if (cargando) View.GONE else View.VISIBLE
    }

    private fun alcanzable(): Boolean = try {
        val c = URL(PANEL).openConnection() as HttpURLConnection
        c.connectTimeout = 1500
        c.readTimeout = 1500
        val codigo = c.responseCode
        c.disconnect()
        codigo in 200..499
    } catch (e: Exception) {
        false
    }

    private fun tailscaleInstalado(): Boolean = try {
        packageManager.getPackageInfo(TAILSCALE, 0)
        true
    } catch (e: Exception) {
        false
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.visibility == View.VISIBLE && web.canGoBack()) web.goBack()
        else super.onBackPressed()
    }
}
