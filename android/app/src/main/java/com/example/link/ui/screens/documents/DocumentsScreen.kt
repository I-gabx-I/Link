package com.example.link.ui.screens.documents

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.link.data.DocumentAccessMode
import com.example.link.ui.components.AppToggleRow
import com.example.link.ui.components.LinkCard
import com.example.link.ui.components.LinkIconType
import com.example.link.ui.components.LinkTopBar
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.theme.LinkMuted

@Composable
fun DocumentsScreen(viewModel: DocumentsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    // Al volver de la pantalla de permisos del sistema, se vuelve a comprobar si se concedió
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            // Permiso persistente: la app puede volver a leer la carpeta aunque se cierre
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.onFolderPicked(uri)
        }
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier
                .safeDrawingPadding()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(12.dp))
            LinkTopBar(onBack = onBack)
            Spacer(Modifier.height(20.dp))
            Text("Documentos", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Para que el asistente pueda buscar y leer tus PDF.",
                color = LinkMuted,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(20.dp))

            AppToggleRow(
                icon = LinkIconType.Lock,
                title = "Permitir que la IA lea mis documentos",
                subtitle = "Si está apagado, el asistente no lee nada.",
                checked = state.consent,
                onCheckedChange = viewModel::onConsentChange
            )

            Spacer(Modifier.height(24.dp))
            Text("MODO DE ACCESO", color = LinkMuted, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(10.dp))

            ModeOption(
                selected = state.mode == DocumentAccessMode.FOLDER,
                title = "Una carpeta (recomendado)",
                description = "La IA solo puede leer los PDF de la carpeta que elijas.",
                onSelect = { viewModel.onModeChange(DocumentAccessMode.FOLDER) }
            )
            Spacer(Modifier.height(10.dp))
            ModeOption(
                selected = state.mode == DocumentAccessMode.ALL_FILES,
                title = "Todos los archivos",
                description = "La IA puede buscar PDF en todo el teléfono. Pide un permiso especial.",
                onSelect = { viewModel.onModeChange(DocumentAccessMode.ALL_FILES) }
            )

            Spacer(Modifier.height(20.dp))
            if (state.mode == DocumentAccessMode.FOLDER) {
                Text(
                    state.folderName?.let { "Carpeta elegida: $it" } ?: "Todavía no elegiste una carpeta.",
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(Modifier.height(12.dp))
                SecondaryButton(
                    text = if (state.folderName == null) "Elegir carpeta" else "Cambiar carpeta",
                    onClick = { folderPicker.launch(null) }
                )
            } else if (!state.allFilesAvailable) {
                Text(
                    "Esta opción solo está disponible en Android 11 o superior. Usa \"Una carpeta\".",
                    style = MaterialTheme.typography.bodyLarge
                )
            } else {
                Text(
                    if (state.allFilesGranted) "Permiso concedido." else "El permiso todavía no está concedido.",
                    style = MaterialTheme.typography.bodyLarge
                )
                if (!state.allFilesGranted) {
                    Spacer(Modifier.height(12.dp))
                    SecondaryButton(
                        text = "Ir a conceder el permiso",
                        onClick = { openAllFilesSettings(context) }
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ModeOption(selected: Boolean, title: String, description: String, onSelect: () -> Unit) {
    LinkCard(Modifier.selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(description, color = LinkMuted, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private fun openAllFilesSettings(context: android.content.Context) {
    val forThisApp = Intent(
        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.parse("package:${context.packageName}")
    )
    // Si el teléfono no tiene la pantalla específica, se abre la lista general
    runCatching { context.startActivity(forThisApp) }
        .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } }
}
