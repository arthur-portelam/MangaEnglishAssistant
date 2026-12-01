package com.mangaenglish.assistant.presentation.home

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mangaenglish.assistant.presentation.theme.MangaEnglishAssistantTheme

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.onToggleAssistantClick()
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (message != null) {
            onShowMessage(message)
            viewModel.onSnackbarShown()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshOverlayPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    HomeScreen(
        uiState = uiState,
        onOpenOverlaySettings = { openOverlayPermissionSettings(context) },
        onToggleAssistantClick = {
            if (!uiState.isAssistantRunning &&
                uiState.hasOverlayPermission &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.onToggleAssistantClick()
            }
        },
        modifier = modifier,
    )
}

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onOpenOverlaySettings: () -> Unit,
    onToggleAssistantClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Assistente de leitura em inglês (nível A1–A2)",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )

        Text(
            text = "Ative a bolha flutuante para capturar balões de fala sobre o leitor de mangá. Todas as análises são salvas no Histórico e você pode revisar expressões no Vocabulário.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OverlayPermissionCard(
            isGranted = uiState.hasOverlayPermission,
            isLowRamDevice = uiState.isLowRamDevice,
            onOpenOverlaySettings = onOpenOverlaySettings,
        )

        AssistantServiceCard(
            isRunning = uiState.isAssistantRunning,
            isExpanded = uiState.isAssistantExpanded,
        )

        Button(
            onClick = onToggleAssistantClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            colors = if (uiState.isAssistantRunning) {
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                ButtonDefaults.buttonColors()
            },
        ) {
            Icon(
                imageVector = if (uiState.isAssistantRunning) Icons.Default.Close else Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (uiState.isAssistantRunning) "Parar Assistente" else "Iniciar Assistente",
            )
        }

        uiState.statusMessage?.let { message ->
            StatusFeedbackBanner(
                message = message,
                isPositive = uiState.isPositiveStatus,
            )
        }
    }
}

@Composable
private fun OverlayPermissionCard(
    isGranted: Boolean,
    isLowRamDevice: Boolean,
    onOpenOverlaySettings: () -> Unit,
) {
    val containerColor = if (isGranted) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = if (isGranted) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (isGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = if (isGranted) "Permissão concedida" else "Permissão pendente",
                    modifier = Modifier.size(24.dp),
                )
                Column {
                    Text(
                        text = "Sobreposição a outros apps",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = if (isGranted) "Status: Concedida" else "Status: Pendente",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Text(
                text = when {
                    isGranted ->
                        "Tudo certo! O aplicativo já tem autorização para exibir janelas flutuantes sobre leitores de mangá."
                    isLowRamDevice ->
                        "Dispositivo Android Go detectado. Se o sistema bloquear esta opção nas Configurações, libere via ADB: adb shell appops set com.mangaenglish.assistant SYSTEM_ALERT_WINDOW allow"
                    else ->
                        "Esta permissão é necessária para exibir o assistente sobre outros apps. Ao abrir as configurações, encontre Manga English Assistant e ative a opção."
                },
                style = MaterialTheme.typography.bodyMedium,
            )

            if (!isGranted) {
                FilledTonalButton(
                    onClick = onOpenOverlaySettings,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Conceder Permissão")
                }
            }
        }
    }
}

@Composable
private fun AssistantServiceCard(
    isRunning: Boolean,
    isExpanded: Boolean,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (isRunning) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (isRunning) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = if (isRunning) "Assistente Flutuante: Ativo" else "Assistente Flutuante: Inativo",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = when {
                    isRunning && isExpanded -> "Modo atual: Painel expandido aberto sobre a tela."
                    isRunning -> "Modo atual: Bolha \"Aa\" minimizada (arraste para qualquer borda ou toque para abrir)."
                    else -> "Toque em \"Iniciar Assistente\" para exibir a bolha sobre outros aplicativos."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun StatusFeedbackBanner(
    message: String,
    isPositive: Boolean,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (isPositive) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.errorContainer
        },
        contentColor = if (isPositive) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onErrorContainer
        },
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(14.dp),
        )
    }
}

private fun openOverlayPermissionSettings(context: Context) {
    val packageUri = Uri.parse("package:${context.packageName}")
    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri).apply {
        if (context !is Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        val fallbackIntent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(fallbackIntent)
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenStoppedPreview() {
    MangaEnglishAssistantTheme {
        HomeScreen(
            uiState = HomeUiState(
                hasOverlayPermission = true,
                isAssistantRunning = false,
            ),
            onOpenOverlaySettings = {},
            onToggleAssistantClick = {},
        )
    }
}
