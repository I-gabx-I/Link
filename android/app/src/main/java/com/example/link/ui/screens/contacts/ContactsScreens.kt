package com.example.link.ui.screens.contacts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.link.data.Contact
import com.example.link.ui.components.ContactCard
import com.example.link.ui.components.LinkCard
import com.example.link.ui.components.LinkIcon
import com.example.link.ui.components.LinkIconType
import com.example.link.ui.components.LinkTopBar
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.theme.LinkBackground
import com.example.link.ui.theme.LinkBlue
import com.example.link.ui.theme.LinkMuted

private fun channelsLabel(contact: Contact): String {
    val names = contact.channels.map {
        when (it) {
            "whatsapp" -> "WhatsApp"
            "llamadas" -> "Llamadas"
            "telegram" -> "Telegram"
            else -> it
        }
    }
    return names.joinToString(" / ").ifEmpty { "Sin canales" }
}

// Importantes reales, alta a mano y acceso a la lista completa
@Composable
fun ColumnScope.ImportantContactsSection(viewModel: ContactsViewModel, onViewAll: () -> Unit) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }

    val error = state.error
    when {
        error != null -> {
            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Reintentar", viewModel::load)
        }
        !state.loaded -> CircularProgressIndicator(color = LinkBlue)
        state.important.isEmpty() ->
            Text("Todavía no hay contactos importantes", color = LinkMuted, style = MaterialTheme.typography.bodyMedium)
        else -> state.important.forEachIndexed { index, contact ->
            if (index > 0) Spacer(Modifier.height(11.dp))
            ContactCard(contact.name, contact.relation, channelsLabel(contact), primary = index == 0)
        }
    }
    Spacer(Modifier.height(8.dp))
    TextButton(onClick = viewModel::openForm, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        LinkIcon(LinkIconType.Plus, "Agregar", Modifier.size(20.dp))
        Spacer(Modifier.size(8.dp))
        Text("+ Agregar contacto", fontWeight = FontWeight.Bold)
    }
    if (state.total > 0) {
        SecondaryButton("Ver todos (${state.total})", onViewAll)
    }
    state.form?.let { AddContactDialog(viewModel, it) }
}

@Composable
private fun AddContactDialog(viewModel: ContactsViewModel, form: ContactForm) {
    AlertDialog(
        onDismissRequest = { if (!form.saving) viewModel.closeForm() },
        title = { Text("Agregar contacto") },
        text = {
            Column {
                FormField("Nombre", form.name, form.errors["name"], viewModel::setName)
                FormField("Teléfono", form.phone, form.errors["phone"], viewModel::setPhone, KeyboardType.Phone)
                FormField("Relación (opcional)", form.relation, form.errors["relation"], viewModel::setRelation)
                // Con errores por campo el mensaje general sobra
                if (form.errors.isEmpty()) {
                    form.message?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = viewModel::submit, enabled = !form.saving) {
                Text(if (form.saving) "Guardando…" else "Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = viewModel::closeForm, enabled = !form.saving) { Text("Cancelar") }
        }
    )
}

@Composable
private fun FormField(
    label: String,
    value: String,
    error: String?,
    onValueChange: (String) -> Unit,
    keyboard: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
    )
}

@Composable
fun AllContactsScreen(viewModel: AllContactsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    Column(
        Modifier.fillMaxSize().background(LinkBackground).statusBarsPadding().navigationBarsPadding().padding(22.dp)
    ) {
        LinkTopBar(onBack = onBack)
        Spacer(Modifier.height(18.dp))
        Text("Todos los contactos", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::onQueryChange,
            label = { Text("Buscar") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        state.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(state.contacts, key = { it.id }) { contact ->
                ContactRow(
                    contact = contact,
                    enabled = state.busyId == null,
                    onToggle = { viewModel.toggleImportant(contact) },
                    onDelete = { viewModel.askDelete(contact) }
                )
                Spacer(Modifier.height(10.dp))
            }
            item {
                when {
                    state.loading -> CircularProgressIndicator(color = LinkBlue)
                    state.contacts.size < state.total -> SecondaryButton("Ver más", viewModel::loadMore)
                    state.contacts.isEmpty() && state.error == null ->
                        Text("No hay contactos que mostrar", color = LinkMuted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
    state.toDelete?.let { contact ->
        AlertDialog(
            onDismissRequest = viewModel::cancelDelete,
            title = { Text("¿Eliminar a ${contact.name}?") },
            text = { Text("El asistente ya no podrá llamarle ni escribirle.") },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDelete) {
                    Text("Eliminar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = viewModel::cancelDelete) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun ContactRow(contact: Contact, enabled: Boolean, onToggle: () -> Unit, onDelete: () -> Unit) {
    LinkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(contact.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOf(contact.relation, channelsLabel(contact)).filter { it.isNotBlank() }.joinToString(" · "),
                    color = LinkMuted,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            val starLabel = if (contact.important) "Quitar de importantes" else "Marcar como importante"
            TextButton(onClick = onToggle, enabled = enabled, modifier = Modifier.semantics { contentDescription = starLabel }) {
                Text(if (contact.important) "★" else "☆", color = LinkBlue, fontSize = 26.sp)
            }
        }
        TextButton(onClick = onDelete, enabled = enabled) {
            Text("Eliminar", color = MaterialTheme.colorScheme.error)
        }
    }
}
