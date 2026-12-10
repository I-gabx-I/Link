package com.example.link.ui.screens.caregiver

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.link.device.ReturnShortcut
import com.example.link.ui.components.AppToggleRow
import com.example.link.ui.components.LinkCard
import com.example.link.ui.components.LinkIconType
import com.example.link.ui.components.LinkTopBar
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.theme.LinkMuted

@Composable
fun ReturnShortcutScreen(shortcut: ReturnShortcut, onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var enabled by remember { mutableStateOf(shortcut.enabled) }
    var overlay by remember { mutableStateOf(shortcut.canShowBubble) }
    var notifications by remember { mutableStateOf(shortcut.canNotify) }
    var askedForNotifications by rememberSaveable { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycle, shortcut) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlay = shortcut.canShowBubble
                notifications = shortcut.canNotify
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val requestNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifications = shortcut.canNotify
    }
    val openSettings: (Intent) -> Unit = { intent ->
        message = null
        runCatching { context.startActivity(intent) }
            .onFailure { message = "No pude abrir ese ajuste. Puedes buscar GUARDIAN en los ajustes de Android." }
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        LinkTopBar(onBack = onBack)
        Text("Volver a GUARDIAN", style = MaterialTheme.typography.headlineMedium)
        Text("Muestra un acceso rápido cuando abras otra aplicación desde el asistente.", color = LinkMuted)
        AppToggleRow(
            icon = LinkIconType.Apps,
            title = "Acceso rápido",
            subtitle = "Solo aparece al abrir una aplicación desde GUARDIAN.",
            checked = enabled,
            onCheckedChange = {
                enabled = it
                shortcut.enabled = it
            },
        )
        if (enabled && shortcut.supportsBubble) {
            LinkCard {
                Text("Botón flotante", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (overlay) "Arrastra el escudo para moverlo. Tócalo para regresar o mantenlo presionado para ocultarlo."
                    else "Permite que Android muestre el escudo encima de otras aplicaciones.",
                    modifier = Modifier.padding(vertical = 8.dp), color = LinkMuted,
                )
                if (!overlay) SecondaryButton("Permitir botón flotante", {
                    openSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null)))
                })
            }
        }
        if (enabled) {
            LinkCard {
                Text("Notificación silenciosa", style = MaterialTheme.typography.titleMedium)
                Text("Abre el panel de notificaciones para volver aunque el botón flotante no esté visible.",
                    modifier = Modifier.padding(vertical = 8.dp), color = LinkMuted)
                if (notifications) Text("Notificaciones permitidas.") else {
                    SecondaryButton("Permitir notificaciones", {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedForNotifications &&
                            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            askedForNotifications = true
                            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            openSettings(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                        } else {
                            openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                        }
                    })
                }
            }
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
