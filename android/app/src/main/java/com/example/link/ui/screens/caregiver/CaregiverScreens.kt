package com.example.link.ui.screens.caregiver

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.example.link.ui.screens.setup.ConfigViewModel
import com.example.link.ui.screens.setup.ConfigPhase
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.link.ui.components.ActivityRow
import com.example.link.ui.components.CaregiverBottomBar
import com.example.link.ui.components.LinkCard
import com.example.link.ui.components.LinkIcon
import com.example.link.ui.components.LinkIconType
import com.example.link.ui.components.LinkLogo
import com.example.link.ui.components.LinkTopBar
import com.example.link.ui.components.PrimaryButton
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.components.SectionDivider
import com.example.link.ui.components.SettingRow
import com.example.link.ui.theme.LinkBackground
import com.example.link.ui.theme.LinkBlue
import com.example.link.ui.theme.LinkBlueSoft
import com.example.link.ui.theme.LinkBorder
import com.example.link.ui.theme.LinkInk
import com.example.link.ui.theme.LinkMuted
import com.example.link.ui.theme.LinkSuccess
import com.example.link.ui.theme.LinkSuccessSoft

@Composable
fun DashboardScreen(
    seniorName: String,
    paused: Boolean,
    onSettings: () -> Unit,
    onPause: () -> Unit,
    onSeniorMode: () -> Unit
) {
    CaregiverPage(
        current = "dashboard",
        onDashboard = {},
        onSettings = onSettings,
        onPause = onPause
    ) {
        Text("PANEL DEL CUIDADOR", color = LinkBlue, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(7.dp))
        Text(if (paused) "Asistente en pausa" else "Todo está en calma", style = MaterialTheme.typography.headlineMedium)
        Text("Resumen de la actividad de $seniorName", color = LinkMuted, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(20.dp))

        LinkCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).background(if (paused) LinkBlueSoft else LinkSuccessSoft, CircleShape), contentAlignment = Alignment.Center) {
                    LinkIcon(
                        if (paused) LinkIconType.Pause else LinkIconType.Check,
                        if (paused) "En pausa" else "Activo",
                        Modifier.size(23.dp),
                        if (paused) LinkBlue else LinkSuccess
                    )
                }
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(seniorName, style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (paused) "Asistente en pausa" else "Asistente activo",
                        color = if (paused) LinkBlue else LinkSuccess,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                if (paused) "$seniorName no podrá usarlo hasta que lo reactives."
                else "Guardian está listo para ayudar cuando $seniorName lo necesite.",
                color = LinkMuted,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Spacer(Modifier.height(14.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard("3", "consultas", "realizadas hoy", Modifier.weight(1f))
            MetricCard("0", "alertas", "por revisar", Modifier.weight(1f), success = true)
        }
        Spacer(Modifier.height(22.dp))
        Text("Actividad reciente", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(10.dp))
        LinkCard {
            ActivityRow(LinkIconType.Phone, "Llamó a María", "Hoy · 10:42")
            SectionDivider()
            ActivityRow(LinkIconType.Calendar, "Consultó su calendario", "Hoy · 8:15")
            SectionDivider()
            ActivityRow(LinkIconType.Message, "Preparó mensaje para María", "Ayer · 17:30")
        }
        Spacer(Modifier.height(22.dp))
        Text("Accesos rápidos", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(10.dp))
        SettingRow(LinkIconType.Person, "Contactos", "María, Dr. López y 2 más", onSettings)
        Spacer(Modifier.height(9.dp))
        SettingRow(LinkIconType.Apps, "Aplicaciones", "WhatsApp, llamadas y calendario", onSettings)
        Spacer(Modifier.height(9.dp))
        SettingRow(LinkIconType.Lock, "Permisos", "Confirmar mensajes y llamadas", onSettings)
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Abrir modo adulto mayor", onSeniorMode, leadingIcon = LinkIconType.Microphone)
        Spacer(Modifier.height(10.dp))
        SecondaryButton(if (paused) "Reactivar asistente" else "Pausar asistente", onPause)
    }
}

@Composable
private fun MetricCard(
    number: String,
    label: String,
    detail: String,
    modifier: Modifier,
    success: Boolean = false
) {
    Surface(
        modifier = modifier,
        color = Color.White,
        shape = RoundedCornerShape(17.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, LinkBorder)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(number, color = if (success) LinkSuccess else LinkBlue, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(label, fontWeight = FontWeight.Bold)
            Text(detail, color = LinkMuted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun SettingsScreen(
    seniorName: String,
    personal: Boolean,
    paused: Boolean,
    onBack: () -> Unit,
    onUsageMode: () -> Unit,
    onDashboard: () -> Unit,
    onPause: () -> Unit,
    onContacts: () -> Unit,
    onSeniorData: () -> Unit,
    onApps: () -> Unit,
    onPermissions: () -> Unit,
    onSeniorMode: () -> Unit,
    onConnection: () -> Unit,
    onDocuments: () -> Unit,
    onLogout: () -> Unit
) {
    val content: @Composable ColumnScope.() -> Unit = {
        if (!personal) {
            Text("PANEL DEL CUIDADOR", color = LinkBlue, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(7.dp))
        }
        Text(if (personal) "Ajustes" else "Configuración", style = MaterialTheme.typography.headlineMedium)
        Text(
            if (personal) "Ajusta Guardian a tu manera" else "Ajustes para acompañar a $seniorName",
            color = LinkMuted,
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(24.dp))
        Text("USO DIARIO", color = LinkMuted, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(10.dp))
        // Con cuidador, la pausa está en la barra inferior
        if (personal) {
            SettingRow(
                LinkIconType.Pause,
                if (paused) "Reactivar asistente" else "Pausar asistente",
                if (paused) "Guardian está en pausa" else "Guardian está activo",
                onPause
            )
            Spacer(Modifier.height(10.dp))
        }
        SettingRow(LinkIconType.Person, "Contactos importantes", if (personal) "Tus personas de confianza" else "Personas de confianza", onContacts)
        Spacer(Modifier.height(10.dp))
        SettingRow(
            LinkIconType.Person,
            if (personal) "Tus datos" else "Datos del adulto mayor",
            if (personal) "Tu nombre y cómo llamarte" else "Nombre y cómo llamarlo",
            onSeniorData
        )
        Spacer(Modifier.height(10.dp))
        SettingRow(LinkIconType.Person, "¿Quién usa Guardian?", if (personal) "Yo" else "Un familiar", onUsageMode)
        Spacer(Modifier.height(10.dp))
        SettingRow(LinkIconType.Apps, "Aplicaciones", "Herramientas disponibles", onApps)
        Spacer(Modifier.height(10.dp))
        SettingRow(LinkIconType.Lock, "Permisos", "Control antes de actuar", onPermissions)
        Spacer(Modifier.height(10.dp))
        SettingRow(LinkIconType.Settings, "Conexión del asistente", "Dirección del backend", onConnection)
        Spacer(Modifier.height(10.dp))
        SettingRow(LinkIconType.Lock, "Documentos", "Permite que la IA lea tus PDF", onDocuments)
        Spacer(Modifier.height(10.dp))
        SettingRow(LinkIconType.Person, "Cerrar sesión", null, onLogout)
        if (!personal) {
            Spacer(Modifier.height(24.dp))
            Text("EXPERIENCIA", color = LinkMuted, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(10.dp))
            LinkCard {
                Text("Modo adulto mayor", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text("Vista sencilla que $seniorName usará a diario.", color = LinkMuted, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(14.dp))
                PrimaryButton("Abrir modo adulto mayor", onSeniorMode)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("Los cambios se pueden hacer en cualquier momento.", color = LinkMuted, style = MaterialTheme.typography.bodyMedium)
    }
    if (personal) {
        PersonalPage(onBack, content)
    } else {
        CaregiverPage(
            current = "settings",
            onDashboard = onDashboard,
            onSettings = {},
            onPause = onPause,
            content = content
        )
    }
}

@Composable
fun PauseAssistantScreen(
    config: ConfigViewModel,
    seniorName: String,
    onBack: () -> Unit,
    onDashboard: () -> Unit,
    onSettings: () -> Unit,
    onCheckConnection: () -> Unit
) {
    val state by config.state.collectAsState()
    LaunchedEffect(Unit) { config.load() }
    val personal = state.forSelf
    val paused = state.paused
    val onExit = if (personal) onBack else onDashboard

    val content: @Composable ColumnScope.() -> Unit = {
        if (!personal) {
            Text("PANEL DEL CUIDADOR", color = LinkBlue, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(7.dp))
        }
        Text(if (paused) "Asistente pausado" else "¿Pausar el asistente?", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(18.dp))
        when (state.phase) {
            ConfigPhase.Loading -> CircularProgressIndicator(color = LinkBlue)
            ConfigPhase.LoadFailed -> {
                Text(state.loadError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                SecondaryButton("Reintentar", { config.load() })
                if (state.connectionError) {
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("Revisar conexión", onCheckConnection)
                }
            }
            ConfigPhase.Ready -> {
                LinkCard {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(92.dp).background(LinkBlueSoft, CircleShape), contentAlignment = Alignment.Center) {
                            LinkIcon(
                                if (paused) LinkIconType.Pause else LinkIconType.Check,
                                if (paused) "Pausado" else "Activo",
                                Modifier.size(44.dp),
                                if (paused) LinkBlue else LinkSuccess,
                                4.dp
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(if (paused) "Guardian está en pausa" else "Guardian está activo", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            when {
                                personal && paused -> "No responderá hasta que lo reactives."
                                personal -> "Mientras esté pausado, Guardian no responderá."
                                paused -> "$seniorName no podrá usarlo hasta que lo reactives."
                                else -> "Mientras esté pausado, $seniorName no podrá usarlo."
                            },
                            color = LinkMuted,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("La configuración no se perderá.", color = LinkMuted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(18.dp))
                state.pauseError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    if (state.connectionError) {
                        SecondaryButton("Revisar conexión", onCheckConnection)
                        Spacer(Modifier.height(10.dp))
                    }
                }
                PrimaryButton(
                    when {
                        state.pauseSaving -> "Guardando…"
                        paused -> "Reactivar asistente"
                        else -> "Sí, pausar"
                    },
                    { config.setPaused(!paused) },
                    enabled = !state.pauseSaving,
                    leadingIcon = if (paused) null else LinkIconType.Pause
                )
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    when {
                        !paused -> "Cancelar"
                        personal -> "Volver"
                        else -> "Volver al inicio"
                    },
                    onExit
                )
            }
        }
    }

    if (personal) {
        PersonalPage(onBack, content)
    } else {
        CaregiverPage(
            current = "pause",
            onDashboard = onDashboard,
            onSettings = onSettings,
            onPause = {},
            content = content
        )
    }
}

@Composable
private fun PersonalPage(onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(LinkBackground).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        LinkTopBar(onBack = onBack)
        Spacer(Modifier.height(19.dp))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            content = content
        )
    }
}

@Composable
private fun CaregiverPage(
    current: String,
    onDashboard: () -> Unit,
    onSettings: () -> Unit,
    onPause: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(LinkBackground).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        LinkLogo(Modifier.fillMaxWidth(), "Cuidador")
        Spacer(Modifier.height(19.dp))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            content = content
        )
        Spacer(Modifier.height(12.dp))
        CaregiverBottomBar(current, onDashboard, onSettings, onPause)
    }
}
