package com.mangaenglish.assistant.presentation.capture

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.mangaenglish.assistant.service.FloatingAssistantService

/**
 * Activity transparente usada apenas para exibir o diálogo de consentimento
 * do sistema para [android.media.projection.MediaProjection] a partir do serviço flutuante.
 */
class ScreenCapturePermissionActivity : ComponentActivity() {

    private val capturePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val grantedIntent = FloatingAssistantService.createCaptureGrantedIntent(
                context = this,
                resultCode = result.resultCode,
                resultData = data,
            )
            ContextCompat.startForegroundService(this, grantedIntent)
        } else {
            val deniedIntent = FloatingAssistantService.createCaptureDeniedIntent(this)
            runCatching { startService(deniedIntent) }
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            val projectionManager = getSystemService(MediaProjectionManager::class.java)
            if (projectionManager == null) {
                runCatching { startService(FloatingAssistantService.createCaptureDeniedIntent(this)) }
                finish()
                return
            }
            capturePermissionLauncher.launch(projectionManager.createScreenCaptureIntent())
        }
    }

    companion object {
        fun createIntent(context: Context): Intent =
            Intent(context, ScreenCapturePermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
    }
}
