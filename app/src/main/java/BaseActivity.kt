package com.example.plataformaremota

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.cloudinary.android.MediaManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.onesignal.OneSignal

open class BaseActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    // Mantém a opção de desativar o tema automático em telas específicas
    protected open val aplicarTemaAutomatico: Boolean = true

    override fun attachBaseContext(newBase: Context) {
        // 1. Aplica idioma escolhido
        val ctxComIdioma = LanguageManager.aplicarIdioma(newBase)

        // 2. Aplica escala de fonte
        val escala = AcessibilidadePrefs.getFontScaleValue(ctxComIdioma)
        val config = Configuration(ctxComIdioma.resources.configuration)
        config.fontScale = escala

        val ctxFinal = ctxComIdioma.createConfigurationContext(config)
        super.attachBaseContext(ctxFinal)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.BLACK

        if (AcessibilidadePrefs.isReduzirAnimacoes(this)) {
            overridePendingTransition(0, 0)
        }

        if (!CloudinaryManager.iniciado) {
            val config = HashMap<String, String>()
            config["cloud_name"] = "qatmo4ge"
            MediaManager.init(this, config)
            CloudinaryManager.iniciado = true
        }

        // ⭐ ONESIGNAL: Vincula o usuário do Firebase ao Push
        val uidAtual = auth.currentUser?.uid
        if (uidAtual != null) {
            OneSignal.login(uidAtual)
            Log.d("ONESIGNAL_DEBUG", "OneSignal.login() chamado para o UID: $uidAtual")
        } else {
            Log.w("ONESIGNAL_DEBUG", "Nenhum usuário logado no Firebase para vincular ao OneSignal.")
        }

        // ⭐ PERMISSÃO DE NOTIFICAÇÃO (Android 13+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
                Log.d("ONESIGNAL_DEBUG", "Solicitando permissão de notificação nativa.")
            }
        }
    }

    override fun onContentChanged() {
        super.onContentChanged()
        aplicarTema()
        aplicarInsets()
    }

    override fun onResume() {
        super.onResume()
        atualizarStatusAutomatico(online = true)
        aplicarTema()
    }

    override fun onPause() {
        super.onPause()
        atualizarStatusAutomatico(online = false) // Dispara o offline assim que sair
    }

    override fun finish() {
        super.finish()
        if (AcessibilidadePrefs.isReduzirAnimacoes(this)) {
            overridePendingTransition(0, 0)
        }
    }

    // Substitua a função atual por esta:
    private fun atualizarStatusAutomatico(online: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        val novoStatus = if (online) ThemeManager.STATUS_ONLINE else ThemeManager.STATUS_OFFLINE

        db.collection("usuarios").document(uid).get()
            .addOnSuccessListener { doc ->
                val statusAtual = doc.getString("status") ?: ThemeManager.STATUS_OFFLINE

                // ⭐ Se o usuário escolheu "Não Perturbe" ou "Invisível" manualmente, a gente respeita.
                // Só mudamos automaticamente se estiver Online, Ausente ou Offline.
                val podeAtualizar = statusAtual == ThemeManager.STATUS_ONLINE ||
                        statusAtual == ThemeManager.STATUS_AUSENTE ||
                        statusAtual == ThemeManager.STATUS_OFFLINE

                if (podeAtualizar && statusAtual != novoStatus) {
                    db.collection("usuarios").document(uid).update("status", novoStatus)
                }
            }
    }

    private fun aplicarTema() {
        if (!aplicarTemaAutomatico) return

        val root = findViewById<ViewGroup>(android.R.id.content) ?: return
        val altoContraste = AcessibilidadePrefs.isAltoContraste(this)

        if (altoContraste) {
            root.setBackgroundColor(Color.BLACK)
        } else {
            ThemeManager.aplicarBackground(this, root)
        }

        if (root.childCount > 0) {
            val firstChild = root.getChildAt(0)

            if (altoContraste) {
                firstChild.setBackgroundColor(Color.BLACK)
            } else {
                ThemeManager.aplicarBackground(this, firstChild)
            }

            ThemeManager.aplicarCores(this, firstChild)

            if (altoContraste) {
                ThemeManager.aplicarAltoContraste(firstChild)
            } else {
                ThemeManager.aplicarCoresTexto(this, firstChild)
            }
        }
    }

    private fun aplicarInsets() {
        val root = findViewById<ViewGroup>(android.R.id.content)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())

            view.updatePadding(
                left = sysBars.left,
                top = sysBars.top,
                right = sysBars.right,
                bottom = maxOf(sysBars.bottom, ime.bottom)
            )

            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(root)
    }

    protected fun trocarTema(novoTema: String) {
        ThemeManager.setTema(this, novoTema)
        recreate()
    }
}