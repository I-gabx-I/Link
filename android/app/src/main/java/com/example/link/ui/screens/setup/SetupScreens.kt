package com.example.link.ui.screens.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.link.data.MODE_AUTO
import com.example.link.data.MODE_CONFIRM
import com.example.link.data.ServiceConfig
import com.example.link.ui.components.AppToggleRow
import com.example.link.ui.components.ContactCard
import com.example.link.ui.components.InfoPanel
import com.example.link.ui.components.LinkCard
import com.example.link.ui.components.LinkIcon
import com.example.link.ui.components.LinkIconType
import com.example.link.ui.components.LinkLogo
import com.example.link.ui.components.LinkTopBar
import com.example.link.ui.components.PrimaryButton
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.components.SetupScaffold
import com.example.link.ui.theme.LinkBackground
import com.example.link.ui.theme.LinkBlue
import com.example.link.ui.theme.LinkBlueSoft
import com.example.link.ui.theme.LinkBorder
import com.example.link.ui.theme.LinkInk
import com.example.link.ui.theme.LinkMuted
import com.example.link.ui.theme.LinkSuccess
import com.example.link.ui.theme.LinkSuccessSoft

// El flujo de configuración inicial (pasos 1 a 6) y las pantallas de Configuración usan
// los mismos contenidos y el mismo ConfigViewModel: lo que se ve viene del servidor.

@Composable
fun AccountTypeScreen(config: ConfigViewModel, onContinue: () -> Unit) {
    val state by config.state.collectAsState()
    SetupScaffold(
        step = 1,
        title = "¿Para quién es esta cuenta?",
        subtitle = "Elige cómo quieres configurar Guardian.",
        onContinue = onContinue,
        roleLabel = roleLabelFor(state.forSelf)
    ) {
        UsageModeChoices(forSelf = state.forSelf, onSelect = config::setForSelf)
        Spacer(Modifier.height(22.dp))
        InfoPanel(
            "Pensado para acompañar",
            if (state.forSelf) "Tú preparas el asistente y lo usas cada día con una interfaz sencilla."
            else "El cuidador prepara el asistente; tu familiar lo usa cada día con una interfaz sencilla."
        )
    }
}

private fun roleLabelFor(forSelf: Boolean) = if (forSelf) null else "Cuidador"

@Composable
private fun UsageModeChoices(forSelf: Boolean, onSelect: (Boolean) -> Unit) {
    Column {
        ChoiceCard(
            title = "Para un familiar",
            description = "Configuraré Guardian para acompañar a un ser querido.",
            icon = LinkIconType.Person,
            selected = !forSelf,
            onClick = { onSelect(false) }
        )
        Spacer(Modifier.height(12.dp))
        ChoiceCard(
            title = "Para mí",
            description = "Usaré Guardian en este teléfono.",
            icon = LinkIconType.Logo,
            selected = forSelf,
            onClick = { onSelect(true) }
        )
    }
}

@Composable
private fun ChoiceCard(
    title: String,
    description: String,
    icon: LinkIconType,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.RadioButton, onClick = onClick),
        color = Color.White,
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, if (selected) LinkBlue else LinkBorder)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).background(LinkBlueSoft, CircleShape), contentAlignment = Alignment.Center) {
                LinkIcon(icon, title, Modifier.size(24.dp))
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(3.dp))
                Text(description, color = LinkMuted, style = MaterialTheme.typography.bodyMedium)
            }
            Box(
                Modifier.size(22.dp).border(2.dp, if (selected) LinkBlue else LinkBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (selected) Box(Modifier.size(11.dp).background(LinkBlue, CircleShape))
            }
        }
    }
}

@Composable
fun SeniorDataScreen(config: ConfigViewModel, onBack: () -> Unit, onContinue: () -> Unit) {
    val state by config.state.collectAsState()
    SetupScaffold(
        step = 2,
        title = if (state.forSelf) "Tus datos" else "Datos del adulto mayor",
        subtitle = if (state.forSelf) "Estos datos ayudan a que Guardian se dirija a ti de forma cercana."
        else "Estos datos ayudan a que Guardian se dirija a él de forma cercana.",
        continueText = "Guardar y continuar",
        continueEnabled = !state.dataHasErrors,
        onContinue = onContinue,
        onBack = onBack,
        roleLabel = roleLabelFor(state.forSelf)
    ) {
        SeniorDataFields(config)
        Spacer(Modifier.height(22.dp))
        InfoPanel(if (state.forSelf) "Un trato a tu manera" else "Un trato a su manera", "Podrás editar estos datos cuando quieras.")
    }
}

// Campos reales con la misma validación que el servidor; el error sale debajo del campo
@Composable
fun ColumnScope.SeniorDataFields(config: ConfigViewModel) {
    val state by config.state.collectAsState()
    // No se regaña con el campo vacío antes de que la persona escriba (aunque "Continuar" ya esté deshabilitado)
    var touched by remember { mutableStateOf(false) }
    FormField(
        label = if (state.forSelf) "Tu nombre completo" else "Nombre completo",
        value = state.seniorName,
        error = if (touched || state.serverErrors.containsKey("senior_name")) state.seniorNameError else null,
        onValueChange = { touched = true; config.setSeniorName(it) }
    )
    Spacer(Modifier.height(14.dp))
    FormField(
        label = if (state.forSelf) "¿Cómo quieres que te llame el asistente?" else "¿Cómo quieres que lo llame el asistente?",
        value = state.preferredName,
        error = state.preferredNameError,
        hint = "Si lo dejas vacío, usaré el nombre completo.",
        onValueChange = { config.setPreferredName(it) }
    )
}

@Composable
private fun FormField(label: String, value: String, error: String?, hint: String? = null, onValueChange: (String) -> Unit) {
    Column {
        Text(label, color = LinkInk, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            isError = error != null,
            supportingText = {
                val text = error ?: hint
                if (text != null) Text(text)
            },
            shape = RoundedCornerShape(15.dp)
        )
    }
}

@Composable
fun ContactsScreen(config: ConfigViewModel, importViewModel: ContactsImportViewModel, onBack: () -> Unit, onContinue: () -> Unit) {
    val state by config.state.collectAsState()
    var extraContact by remember { mutableStateOf(false) }
    SetupScaffold(
        step = 3,
        title = "Contactos importantes",
        subtitle = if (state.forSelf) "Guardian podrá ayudarte a llamar o escribir a estas personas."
        else "Guardian podrá ayudar a ${state.callName.ifBlank { "tu familiar" }} a llamar o escribir a estas personas.",
        onContinue = onContinue,
        onBack = onBack,
        roleLabel = roleLabelFor(state.forSelf)
    ) {
        ContactsContent(extraContact = extraContact, onAdd = { extraContact = true })
        Spacer(Modifier.height(22.dp))
        ContactsImportSection(importViewModel)
        Spacer(Modifier.height(22.dp))
        InfoPanel("Tú decides quién aparece aquí", "Los contactos se pueden editar después.")
    }
}

@Composable
private fun ColumnScope.ContactsContent(extraContact: Boolean, onAdd: () -> Unit) {
    ContactCard("María", "Hija", "WhatsApp / Llamadas", primary = true)
    Spacer(Modifier.height(11.dp))
    ContactCard("Dr. López", "Doctor", "Llamadas")
    if (extraContact) {
        Spacer(Modifier.height(11.dp))
        ContactCard("Ana", "Vecina", "Llamadas")
    }
    Spacer(Modifier.height(8.dp))
    TextButton(onClick = onAdd, enabled = !extraContact, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        LinkIcon(LinkIconType.Plus, "Agregar", Modifier.size(20.dp))
        Spacer(Modifier.size(8.dp))
        Text(if (extraContact) "Contacto agregado" else "+ Agregar contacto", fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AppsScreen(config: ConfigViewModel, onBack: () -> Unit, onContinue: () -> Unit) {
    val state by config.state.collectAsState()
    SetupScaffold(
        step = 4,
        title = "Aplicaciones",
        subtitle = if (state.forSelf) "Elige qué herramientas podrá usar Guardian para ayudarte."
        else "Elige qué herramientas podrá usar Guardian para ayudar a ${state.callName.ifBlank { "tu familiar" }}.",
        onContinue = onContinue,
        onBack = onBack,
        roleLabel = roleLabelFor(state.forSelf)
    ) {
        AppsContent(config)
        Spacer(Modifier.height(22.dp))
        InfoPanel("Solo lo necesario", "Las opciones activas se pueden cambiar en cualquier momento.")
    }
}

private fun iconFor(serviceId: String) = when (serviceId) {
    "mensajes" -> LinkIconType.Message
    "llamadas" -> LinkIconType.Phone
    "calendario" -> LinkIconType.Calendar
    "mapas", "transporte" -> LinkIconType.Location
    "contactos" -> LinkIconType.Person
    else -> LinkIconType.Apps
}

// La lista sale del catálogo del servidor (GET /app/config): la app no la tiene escrita
@Composable
fun ColumnScope.AppsContent(config: ConfigViewModel) {
    val state by config.state.collectAsState()
    state.serverErrors.entries.firstOrNull { it.key.startsWith("services") }?.let {
        ErrorText(it.value)
        Spacer(Modifier.height(10.dp))
    }
    state.services.forEachIndexed { index, service ->
        if (index > 0) Spacer(Modifier.height(10.dp))
        AppToggleRow(iconFor(service.id), service.nombre, service.descripcion, service.enabled) {
            config.setEnabled(service.id, it)
        }
    }
}

@Composable
private fun ErrorText(text: String) {
    Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun PermissionsScreen(config: ConfigViewModel, onBack: () -> Unit, onContinue: () -> Unit) {
    val state by config.state.collectAsState()
    SetupScaffold(
        step = 5,
        title = "Permisos del asistente",
        subtitle = "Reglas simples para que Guardian ayude con claridad y siempre bajo control.",
        onContinue = onContinue,
        onBack = onBack,
        roleLabel = roleLabelFor(state.forSelf)
    ) {
        PermissionsContent(config)
        Spacer(Modifier.height(22.dp))
        InfoPanel("Control y privacidad", "Estas reglas se pueden revisar después desde Configuración.")
    }
}

// Por cada servicio activado: "Automático" o "Pedir confirmación". Los de riesgo alto no se pueden aflojar.
@Composable
fun ColumnScope.PermissionsContent(config: ConfigViewModel) {
    val state by config.state.collectAsState()
    val enabled = state.services.filter { it.enabled }
    if (enabled.isEmpty()) {
        Text(
            "No hay aplicaciones activadas. Actívalas en Aplicaciones.",
            color = LinkMuted,
            style = MaterialTheme.typography.bodyMedium
        )
    }
    enabled.forEachIndexed { index, service ->
        if (index > 0) Spacer(Modifier.height(10.dp))
        ServiceModeCard(service, onMode = { config.setMode(service.id, it) })
    }
}

@Composable
private fun ServiceModeCard(service: ServiceConfig, onMode: (String) -> Unit) {
    LinkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(LinkBlueSoft, CircleShape), contentAlignment = Alignment.Center) {
                LinkIcon(if (service.modeLocked) LinkIconType.Lock else iconFor(service.id), service.nombre, Modifier.size(23.dp))
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(service.nombre, style = MaterialTheme.typography.titleMedium)
                if (service.modeLocked) {
                    Text("Siempre pide confirmación", color = LinkBlue, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (service.modeLocked) {
            // Piso del sistema: el cuidador puede endurecer las reglas, nunca aflojarlas
            Text(
                "Siempre pide confirmación${if (service.motivo.isNotBlank()) " " + service.motivo else ""}.",
                color = LinkMuted,
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeChip("Automático", service.mode == MODE_AUTO, Modifier.weight(1f)) { onMode(MODE_AUTO) }
                ModeChip("Pedir confirmación", service.mode == MODE_CONFIRM, Modifier.weight(1f)) { onMode(MODE_CONFIRM) }
            }
        }
    }
}

@Composable
private fun ModeChip(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable(role = Role.RadioButton, onClick = onClick),
        color = if (selected) LinkBlueSoft else Color.White,
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, if (selected) LinkBlue else LinkBorder)
    ) {
        Box(Modifier.padding(vertical = 12.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
            Text(
                text,
                color = if (selected) LinkBlue else LinkInk,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
fun CompleteScreen(config: ConfigViewModel, onFinish: () -> Unit, onBack: () -> Unit, onCheckConnection: () -> Unit) {
    val state by config.state.collectAsState()
    val enabled = state.services.filter { it.enabled }
    val disabled = state.services.filter { !it.enabled }
    val confirming = enabled.filter { it.modeLocked || it.mode == MODE_CONFIRM }
    val error = state.saveError
    Column(
        Modifier.fillMaxSize().background(LinkBackground).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 14.dp)
    ) {
        LinkLogo(Modifier.fillMaxWidth(), roleLabelFor(state.forSelf))
        Spacer(Modifier.height(20.dp))
        Text("CONFIGURACIÓN · PASO 6 DE 6", color = LinkBlue, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(16.dp))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LinkCard {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(104.dp).background(LinkBlueSoft, CircleShape), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(64.dp).background(LinkBlue, CircleShape), contentAlignment = Alignment.Center) {
                            LinkIcon(LinkIconType.Check, "Configuración completada", Modifier.size(35.dp), Color.White, 3.dp)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text("¡Todo listo!", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(7.dp))
                    Text(
                        if (state.forSelf) "Ya puedes usar el asistente."
                        else "${state.callName.ifBlank { "Tu familiar" }} ya puede usar el asistente.",
                        color = LinkMuted,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(22.dp))
                    Column(Modifier.fillMaxWidth()) {
                        SummaryLine(
                            state.seniorName.trim().ifBlank { "Sin nombre" } +
                                if (state.preferredName.isNotBlank()) " (${if (state.forSelf) "te" else "le"} dirá «${state.preferredName.trim()}»)" else ""
                        )
                        SummaryLine(
                            if (state.contactsImported > 0) "${state.contactsImported} contactos importados"
                            else "Contactos: aún no importaste ninguno"
                        )
                        SummaryLine(
                            if (enabled.isEmpty()) "Ningún servicio habilitado"
                            else "Servicios habilitados: " + enabled.joinToString(", ") { it.nombre }
                        )
                        if (confirming.isNotEmpty()) {
                            SummaryLine("Piden confirmación: " + confirming.joinToString(", ") { it.nombre })
                        }
                        if (disabled.isNotEmpty()) {
                            SummaryLine("Desactivados: " + disabled.joinToString(", ") { it.nombre })
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (error != null) {
                ErrorText(error)
                Spacer(Modifier.height(10.dp))
                if (state.connectionError) {
                    SecondaryButton("Revisar conexión", onCheckConnection)
                    Spacer(Modifier.height(10.dp))
                }
            }
            Text(
                if (state.forSelf) "Puedes ajustar todo después en Ajustes."
                else "Puedes ajustar todo después desde el panel del cuidador.",
                color = LinkMuted,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Atrás", onBack, Modifier.weight(.38f))
            PrimaryButton(
                if (state.saving) "Guardando…" else if (error != null) "Reintentar" else "Finalizar",
                onFinish,
                Modifier.weight(.62f),
                enabled = !state.saving
            )
        }
    }
}

@Composable
private fun SummaryLine(text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).background(LinkSuccessSoft, CircleShape), contentAlignment = Alignment.Center) {
            LinkIcon(LinkIconType.Check, "Listo", Modifier.size(13.dp), LinkSuccess, 2.dp)
        }
        Spacer(Modifier.size(10.dp))
        Text(text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
    }
}

@Composable
fun ContactsSettingsScreen(config: ConfigViewModel, importViewModel: ContactsImportViewModel, onBack: () -> Unit) {
    val state by config.state.collectAsState()
    var extraContact by remember { mutableStateOf(false) }
    SettingsDetailScaffold(
        "Contactos importantes",
        if (state.forSelf) "Personas con quienes puedes comunicarte."
        else "Personas con quienes ${state.callName.ifBlank { "tu familiar" }} puede comunicarse.",
        onBack
    ) {
        ContactsContent(extraContact, onAdd = { extraContact = true })
        Spacer(Modifier.height(22.dp))
        ContactsImportSection(importViewModel)
    }
}

// Las pantallas de Configuración muestran los mismos contenidos del flujo inicial,
// con los valores actuales del servidor, y guardan con PUT /app/config.
@Composable
fun SeniorDataSettingsScreen(config: ConfigViewModel, onBack: () -> Unit, onCheckConnection: () -> Unit) {
    val state by config.state.collectAsState()
    SavingSettingsScaffold(
        config,
        if (state.forSelf) "Tus datos" else "Datos del adulto mayor",
        if (state.forSelf) "Cómo te llamas y cómo quieres que te llame el asistente."
        else "Cómo se llama y cómo quiere que lo llame el asistente.",
        onBack, onCheckConnection, requireValid = true
    ) { SeniorDataFields(config) }
}

@Composable
fun AppsSettingsScreen(config: ConfigViewModel, onBack: () -> Unit, onCheckConnection: () -> Unit) {
    SavingSettingsScaffold(config, "Aplicaciones", "Herramientas disponibles para el uso diario.", onBack, onCheckConnection) { AppsContent(config) }
}

@Composable
fun PermissionsSettingsScreen(config: ConfigViewModel, onBack: () -> Unit, onCheckConnection: () -> Unit) {
    SavingSettingsScaffold(config, "Permisos", "Reglas de confirmación y seguridad.", onBack, onCheckConnection) { PermissionsContent(config) }
}

// La elección queda en la pantalla hasta que el servidor la guarda
@Composable
fun UsageModeSettingsScreen(
    config: ConfigViewModel,
    onBack: () -> Unit,
    onModeSaved: () -> Unit,
    onCheckConnection: () -> Unit,
) {
    val state by config.state.collectAsState()
    var choice by remember { mutableStateOf<Boolean?>(null) }
    val forSelf = choice ?: state.forSelf
    SavingSettingsScaffold(
        config, "¿Quién usa Guardian?", "Cambia cómo se ve la aplicación en este teléfono.", onBack, onCheckConnection,
        forSelf = { forSelf },
        onDone = onModeSaved
    ) { UsageModeChoices(forSelf = forSelf, onSelect = { choice = it }) }
}

@Composable
private fun SavingSettingsScaffold(
    config: ConfigViewModel,
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    onCheckConnection: () -> Unit,
    requireValid: Boolean = false,
    forSelf: () -> Boolean = { config.state.value.forSelf },
    onDone: () -> Unit = onBack,
    content: @Composable ColumnScope.() -> Unit
) {
    val state by config.state.collectAsState()
    // Al abrir se cargan los valores actuales del servidor
    LaunchedEffect(Unit) { config.load() }
    SettingsDetailScaffold(
        title, subtitle, onBack,
        saveEnabled = state.phase == ConfigPhase.Ready && !state.saving && !(requireValid && state.dataHasErrors),
        saveText = if (state.saving) "Guardando…" else "Guardar cambios",
        message = state.loadError ?: state.saveError,
        notes = state.avisos,
        onCheckConnection = if (state.connectionError) onCheckConnection else null,
        // Si el servidor ajustó algo (avisos), se muestra antes de salir
        onSave = {
            config.save(
                completeSetup = false,
                onSaved = { if (config.state.value.avisos.isEmpty()) onDone() },
                forSelf = forSelf()
            )
        },
        onAcknowledge = onDone,
    ) {
        when (state.phase) {
            ConfigPhase.Loading -> CircularProgressIndicator(color = LinkBlue)
            ConfigPhase.LoadFailed -> Column {
                SecondaryButton("Reintentar", { config.load() })
                if (state.connectionError) {
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("Revisar conexión", onCheckConnection)
                }
            }
            ConfigPhase.Ready -> content()
        }
    }
}

@Composable
private fun SettingsDetailScaffold(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    saveEnabled: Boolean = true,
    saveText: String = "Guardar cambios",
    message: String? = null,
    notes: List<String> = emptyList(),
    onCheckConnection: (() -> Unit)? = null,
    onSave: () -> Unit = onBack,
    onAcknowledge: () -> Unit = onBack,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(LinkBackground).statusBarsPadding().navigationBarsPadding().padding(22.dp)
    ) {
        LinkTopBar(onBack = onBack)
        Spacer(Modifier.height(22.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, color = LinkMuted, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(18.dp))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), content = content)
        Spacer(Modifier.height(14.dp))
        if (message != null) {
            ErrorText(message)
            Spacer(Modifier.height(8.dp))
            if (onCheckConnection != null) {
                SecondaryButton("Revisar conexión", onCheckConnection)
                Spacer(Modifier.height(8.dp))
            }
        }
        // Avisos del servidor (por ejemplo, un servicio que no puede quedar en automático)
        notes.forEach {
            Text(it, color = LinkMuted, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
        }
        PrimaryButton(
            if (notes.isNotEmpty()) "Entendido" else saveText,
            if (notes.isNotEmpty()) onAcknowledge else onSave,
            enabled = saveEnabled
        )
    }
}
