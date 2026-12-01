package com.mangaenglish.assistant.data.permission

import android.app.ActivityManager
import android.content.Context
import android.provider.Settings
import com.mangaenglish.assistant.domain.permission.OverlayPermissionChecker

/**
 * Implementação Android para checagem da permissão de overlay e perfil de RAM.
 * Mantém apenas [Context.getApplicationContext] para evitar vazamentos de memória.
 */
class AndroidOverlayPermissionChecker(
    context: Context,
) : OverlayPermissionChecker {

    private val appContext: Context = context.applicationContext

    override fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(appContext)

    override fun isLowRamDevice(): Boolean {
        val activityManager = appContext.getSystemService(ActivityManager::class.java)
        return activityManager?.isLowRamDevice == true
    }
}
