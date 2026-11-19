package com.example.link.ui.screens.setup

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.link.data.normalizedForSearch
import com.example.link.ui.components.LinkCard
import com.example.link.ui.components.PrimaryButton
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.theme.LinkBlue
import com.example.link.ui.theme.LinkMuted

// Bloque "Importar desde el teléfono" que se agrega a las pantallas de Contactos
// (configuración inicial y Configuración → Contactos).
@Composable
fun ContactsImportSection(viewModel: ContactsImportViewModel) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val busy = state.step == ImportStep.Reading || state.step == ImportStep.Importing

    fun hasPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.onPermissionResult(it)
    }

    LinkCard {
        Text("Importar desde el teléfono", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "Así no tienes que guardar a cada persona una por una. Puedes seguir sin importar y hacerlo después.",
            color = LinkMuted,
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(14.dp))
        PrimaryButton(
            "Importar todos mis contactos",
            onClick = { viewModel.onImportAllClick(hasPermission()) },
            enabled = !busy
        )
        Spacer(Modifier.height(10.dp))
        SecondaryButton("Elegir cuáles importar", onClick = { viewModel.onChooseClick(hasPermission()) })

        when (state.step) {
            ImportStep.Reading -> {
                Spacer(Modifier.height(14.dp))
                Text("Leyendo tus contactos…", style = MaterialTheme.typography.bodyLarge)
            }
            ImportStep.Importing -> {
                Spacer(Modifier.height(14.dp))
                Text("Importando… ${state.sent} de ${state.total}", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { if (state.total == 0) 0f else state.sent.toFloat() / state.total },
                    modifier = Modifier.fillMaxWidth(),
                    color = LinkBlue
                )
            }
            else -> {}
        }
        state.message?.let {
            Spacer(Modifier.height(14.dp))
            Text(it, style = MaterialTheme.typography.bodyLarge)
        }
    }

    // Explicación ANTES del diálogo del sistema
    if (state.showPermissionRationale) {
        AlertDialog(
            onDismissRequest = viewModel::onRationaleDismiss,
            title = { Text("Permiso para leer tus contactos") },
            text = {
                Text(
                    "Para importar tus contactos necesito leer los nombres y números de tu agenda. " +
                        "A continuación el teléfono te va a pedir el permiso."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.onRationaleContinue()
                    permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                }) { Text("Continuar") }
            },
            dismissButton = { TextButton(onClick = viewModel::onRationaleDismiss) { Text("Ahora no") } }
        )
    }

    // Consentimiento: sin aceptar no se sube nada
    if (state.showConsent) {
        AlertDialog(
            onDismissRequest = viewModel::onConsentCancel,
            title = { Text("Importar contactos") },
            text = {
                Text(
                    "Se guardarán los nombres y números de tus contactos para que Guardian pueda " +
                        "llamarlos o escribirles. Puedes volver a importarlos cuando quieras."
                )
            },
            confirmButton = { TextButton(onClick = viewModel::onConsentAccept) { Text("Aceptar") } },
            dismissButton = { TextButton(onClick = viewModel::onConsentCancel) { Text("Cancelar") } }
        )
    }

    if (state.step == ImportStep.Picking) ContactPickerDialog(viewModel)
}

@Composable
private fun ContactPickerDialog(viewModel: ContactsImportViewModel) {
    val state by viewModel.state.collectAsState()
    val visible = remember(state.contacts, state.query) {
        val q = state.query.normalizedForSearch()
        if (q.isEmpty()) state.contacts
        else state.contacts.filter { it.name.normalizedForSearch().contains(q) || it.phone.contains(q) }
    }

    Dialog(
        onDismissRequest = viewModel::onPickerCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text("Elegir cuáles importar", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    label = { Text("Buscar por nombre o número") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { viewModel.selectVisible(visible.map { it.id }) }) {
                        Text("Marcar los que se ven")
                    }
                    TextButton(onClick = viewModel::clearSelection) { Text("Quitar marcas") }
                }
                if (visible.isEmpty()) {
                    Text("No hay contactos que coincidan.", color = LinkMuted, style = MaterialTheme.typography.bodyLarge)
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                    items(visible, key = { it.id }) { contact ->
                        val checked = contact.id in state.selected
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .toggleable(value = checked, role = Role.Checkbox, onValueChange = { viewModel.toggle(contact.id) })
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(contact.name, style = MaterialTheme.typography.titleMedium)
                                Text(contact.phone, color = LinkMuted, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                PrimaryButton(
                    "Importar (${state.selected.size})",
                    onClick = viewModel::onPickerConfirm,
                    enabled = state.selected.isNotEmpty()
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton("Cancelar", viewModel::onPickerCancel)
            }
        }
    }
}
