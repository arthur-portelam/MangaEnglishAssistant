package com.mangaenglish.assistant.domain.permission

/**
 * Contrato da camada de domínio para verificar se o aplicativo possui
 * permissão de sobreposição sobre outros aplicativos (SYSTEM_ALERT_WINDOW)
 * e se o dispositivo opera em modo de baixa memória (Android Go).
 */
interface OverlayPermissionChecker {
    fun canDrawOverlays(): Boolean
    fun isLowRamDevice(): Boolean
}
