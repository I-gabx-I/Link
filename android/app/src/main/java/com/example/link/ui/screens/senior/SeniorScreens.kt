package com.example.link.ui.screens.senior

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.link.data.ReplyType
import com.example.link.ui.components.LinkCard
import com.example.link.ui.components.InfoPanel
import com.example.link.ui.components.LinkIcon
import com.example.link.ui.components.LinkIconType
import com.example.link.ui.components.LinkLogo
import com.example.link.ui.components.LinkTopBar
import com.example.link.ui.components.PrimaryButton
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.screens.assistant.AssistantViewModel
import com.example.link.ui.screens.assistant.ReplyCard
import com.example.link.ui.theme.LinkBackground
import com.example.link.ui.theme.LinkBlue
import com.example.link.ui.theme.LinkBlueSoft
import com.example.link.ui.theme.LinkBorder
import com.example.link.ui.theme.LinkInk
import com.example.link.ui.theme.LinkMuted
import com.example.link.ui.theme.LinkSuccess
import com.example.link.ui.theme.LinkSuccessSoft
import com.example.link.ui.theme.LinkWave

@Composable
fun SeniorHomeScreen(
    name: String, // preferred_name del servidor; vacío si todavía no se pudo cargar
    onListen: () -> Unit,
    onWrite: () -> Unit,
    onNotes: () -> Unit,
    accessLabel: String, // "Ajustes" en uso personal, "Cuidador" si la usa un familiar
    onAccess: () -> Unit,
    paused: Boolean,
    pausedHint: String
) {
    Column(
        Modifier.fillMaxSize().background(LinkBackground).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LinkLogo(Modifier.weight(1f))
            TextButton(onClick = onAccess) {
                Text(accessLabel, color = LinkMuted, fontWeight = FontWeight.SemiBold)
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(30.dp))
            Text(if (name.isBlank()) "Buenos días" else "Buenos días,", color = LinkInk, fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 35.sp)
            if (name.isNotBlank()) {
                Text(name, color = LinkInk, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 42.sp)
            }
            Spacer(Modifier.height(10.dp))
            Text("¿En qué puedo ayudarte?", color = LinkMuted, fontSize = 20.sp, lineHeight = 27.sp)
            if (paused) {
                Spacer(Modifier.height(18.dp))
                InfoPanel("Guardian está en pausa", pausedHint)
            }
            Spacer(Modifier.height(34.dp))

            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                LargeMicrophoneButton(enabled = !paused, onClick = onListen)
                Spacer(Modifier.height(12.dp))
                Text(if (paused) "En pausa" else "Toca para hablar", color = LinkMuted, fontSize = 17.sp)
            }
            Spacer(Modifier.height(28.dp))
            PrimaryButton("HABLAR", onListen, Modifier.height(66.dp), enabled = !paused, leadingIcon = LinkIconType.Microphone)
            Spacer(Modifier.height(12.dp))
            SecondaryButton("Escribir una solicitud", onWrite, Modifier.height(60.dp))
            Spacer(Modifier.height(12.dp))
            SecondaryButton("Mis notas", onNotes, Modifier.height(60.dp))
            Spacer(Modifier.height(26.dp))
            Text("Puedes decir:", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            ExamplePhrase(LinkIconType.Phone, "Llama a María")
            Spacer(Modifier.height(9.dp))
            ExamplePhrase(LinkIconType.Calendar, "¿Qué tengo hoy?")
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun LargeMicrophoneButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(176.dp).background(LinkBlueSoft.copy(alpha = .72f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(148.dp).background(Color(0xFFD8E5FF), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.size(124.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
                shape = CircleShape,
                color = if (enabled) LinkBlue else LinkBorder,
                shadowElevation = 7.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    LinkIcon(LinkIconType.Microphone, "Hablar con Guardian", Modifier.size(62.dp), Color.White, 4.dp)
                }
            }
        }
    }
}

@Composable
private fun ExamplePhrase(icon: LinkIconType, phrase: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White,
        shape = RoundedCornerShape(15.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, LinkBorder)
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).background(LinkBlueSoft, CircleShape), contentAlignment = Alignment.Center) {
                LinkIcon(icon, phrase, Modifier.size(17.dp))
            }
            Spacer(Modifier.width(11.dp))
            Text(phrase, color = LinkInk, fontSize = 17.sp)
        }
    }
}

private enum class ListeningPhase { NeedsPermission, Listening, Processing, Understood, Problem }

private fun microphoneGranted(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

// Pantalla de voz del adulto mayor. Escucha con SpeechEngine, muestra el texto en vivo y, al terminar,
// envía lo dicho por el mismo AssistantViewModel que "Escribir una solicitud" (misma tarjeta de respuesta).
@Composable
fun ListeningScreen(
    viewModel: AssistantViewModel,
    onBack: () -> Unit,
    onWrite: () -> Unit,
    onCheckConnection: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(microphoneGranted(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (granted) viewModel.startListening() else viewModel.onMicrophoneDenied()
    }

    // Si el permiso ya estaba concedido, se empieza a escuchar de inmediato
    LaunchedEffect(Unit) { if (hasPermission) viewModel.startListening() }

    // Al salir de la app se cierra el micrófono y se calla la voz; al volver se revisa el permiso
    // (la persona pudo concederlo desde los ajustes).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    viewModel.stopListening()
                    viewModel.stopSpeaking()
                }
                Lifecycle.Event.ON_RESUME -> hasPermission = microphoneGranted(context)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val reply = state.reply
    val replyFailed = reply?.type == ReplyType.ERROR || reply?.type == ReplyType.DENIED
    val phase = when {
        !hasPermission -> ListeningPhase.NeedsPermission
        state.listening -> ListeningPhase.Listening
        state.sending -> ListeningPhase.Processing
        reply != null -> ListeningPhase.Understood
        state.voiceMessage != null -> ListeningPhase.Problem
        else -> ListeningPhase.Listening
    }
    val understood = phase == ListeningPhase.Understood && !replyFailed

    SeniorPage(onBack = { viewModel.stopListening(); onBack() }) {
        Spacer(Modifier.height(26.dp))
        Text(
            when (phase) {
                ListeningPhase.NeedsPermission -> "Necesito tu micrófono"
                ListeningPhase.Listening -> "Te estoy escuchando..."
                ListeningPhase.Processing -> "Un momento..."
                ListeningPhase.Understood -> if (replyFailed) "Hubo un problema" else "Entendido"
                ListeningPhase.Problem -> "No pude escucharte"
            },
            style = MaterialTheme.typography.headlineLarge
        )
        Spacer(Modifier.height(7.dp))
        Text(
            when (phase) {
                ListeningPhase.NeedsPermission ->
                    "Para escucharte necesito permiso para usar el micrófono. Solo escucho cuando tocas HABLAR."
                ListeningPhase.Listening -> "Puedes seguir hablando"
                ListeningPhase.Processing -> "Estoy preparando tu solicitud"
                ListeningPhase.Understood -> "Esta es mi respuesta"
                ListeningPhase.Problem -> state.voiceMessage.orEmpty()
            },
            color = LinkMuted,
            fontSize = 18.sp
        )
        Spacer(Modifier.height(30.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(154.dp).background(LinkBlueSoft, CircleShape), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(122.dp).background(if (understood) LinkSuccess else LinkBlue, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    LinkIcon(
                        if (understood) LinkIconType.Check else LinkIconType.Microphone,
                        if (understood) "Entendido" else "Escuchando",
                        Modifier.size(58.dp),
                        Color.White,
                        4.dp
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Waveform(active = phase == ListeningPhase.Listening)
        }
        Spacer(Modifier.height(28.dp))

        if (phase == ListeningPhase.Listening || phase == ListeningPhase.Processing || phase == ListeningPhase.Understood) {
            LinkCard {
                Text(
                    if (understood) "ENTENDÍ" else "LO QUE ESCUCHÉ",
                    color = if (understood) LinkSuccess else LinkMuted,
                    style = MaterialTheme.typography.labelMedium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    state.heard.ifBlank { "Habla ahora…" },
                    color = if (state.heard.isBlank()) LinkMuted else LinkInk,
                    fontSize = 22.sp,
                    lineHeight = 29.sp,
                    fontWeight = FontWeight.Bold
                )
                if (phase == ListeningPhase.Processing) {
                    Spacer(Modifier.height(8.dp))
                    Text("Procesando…", color = LinkBlue, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        if (reply != null && phase != ListeningPhase.Listening) {
            ReplyCard(
                reply = reply,
                sending = state.sending,
                onConfirm = viewModel::confirm,
                onCancel = viewModel::cancel,
                onSpeak = { viewModel.speak(reply) },
                onCheckConnection = onCheckConnection,
                onPickSuggestion = viewModel::pickDocument
            )
            Spacer(Modifier.height(20.dp))
            state.voiceMessage?.let {
                Text(it, color = LinkMuted, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
            }
        }

        when (phase) {
            ListeningPhase.NeedsPermission -> {
                PrimaryButton("Permitir el micrófono", { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) })
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Abrir ajustes", { openAppSettings(context) })
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Escribir una solicitud", { viewModel.stopListening(); onWrite() })
            }
            ListeningPhase.Listening -> PrimaryButton("Ya terminé", viewModel::stopListening)
            ListeningPhase.Understood, ListeningPhase.Problem -> {
                if (viewModel.speechAvailable) {
                    PrimaryButton("Hablar de nuevo", viewModel::startListening, leadingIcon = LinkIconType.Microphone)
                    Spacer(Modifier.height(10.dp))
                }
                if (phase == ListeningPhase.Problem) {
                    SecondaryButton("Escribir una solicitud", { onWrite() })
                }
            }
            ListeningPhase.Processing -> {}
        }
        Spacer(Modifier.height(10.dp))
        SecondaryButton(
            if (phase == ListeningPhase.Understood) "Volver al inicio" else "Cancelar",
            { viewModel.stopListening(); onBack() }
        )
        Spacer(Modifier.height(12.dp))
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    runCatching { context.startActivity(intent) }
}

@Composable
private fun Waveform(active: Boolean) {
    val bars = if (active) listOf(.30f, .56f, .82f, .48f, 1f, .65f, .88f, .52f, .76f, .42f, .24f)
    else listOf(.18f, .18f, .18f, .18f, .18f, .18f, .18f, .18f, .18f, .18f, .18f)
    Canvas(Modifier.width(132.dp).height(50.dp)) {
        val gap = size.width / (bars.size + 1)
        bars.forEachIndexed { index, value ->
            val barHeight = size.height * value
            drawLine(
                color = if (active) LinkWave else LinkBorder,
                start = Offset(gap * (index + 1), (size.height - barHeight) / 2),
                end = Offset(gap * (index + 1), (size.height + barHeight) / 2),
                strokeWidth = 5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun ConfirmationScreen(
    onBack: () -> Unit,
    onCancel: () -> Unit,
    onDone: () -> Unit
) {
    var confirmed by remember { mutableStateOf(false) }
    SeniorPage(onBack = onBack) {
        Spacer(Modifier.height(26.dp))
        if (!confirmed) {
            Row(
                Modifier.background(LinkSuccessSoft, CircleShape).padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LinkIcon(LinkIconType.Check, "Confirmación requerida", Modifier.size(17.dp), LinkSuccess)
                Spacer(Modifier.width(7.dp))
                Text("Antes de llamar", color = LinkSuccess, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(22.dp))
            Text("¿Quieres llamar\na María?", fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            Text("Confirma para preparar la llamada.", color = LinkMuted, fontSize = 18.sp)
            Spacer(Modifier.height(24.dp))
            LinkCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(68.dp).background(LinkBlueSoft, CircleShape), contentAlignment = Alignment.Center) {
                        Text("M", color = LinkBlue, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("María", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Text("Tu hija", color = LinkMuted, fontSize = 17.sp)
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Surface(color = LinkBlueSoft, shape = RoundedCornerShape(15.dp)) {
                Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                    LinkIcon(LinkIconType.Lock, "Protección", Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Guardian siempre te pedirá permiso antes de llamar o enviar mensajes.", color = LinkMuted, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(24.dp))
            PrimaryButton("Sí, llamar", { confirmed = true }, Modifier.height(66.dp), leadingIcon = LinkIconType.Phone)
            Spacer(Modifier.height(11.dp))
            SecondaryButton("No, cancelar", onCancel, Modifier.height(62.dp))
        } else {
            Spacer(Modifier.height(40.dp))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(132.dp).background(LinkSuccessSoft, CircleShape), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(88.dp).background(LinkSuccess, CircleShape), contentAlignment = Alignment.Center) {
                        LinkIcon(LinkIconType.Check, "Acción preparada", Modifier.size(48.dp), Color.White, 4.dp)
                    }
                }
                Spacer(Modifier.height(28.dp))
                Text("Acción preparada", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text("La llamada a María está lista.", color = LinkMuted, fontSize = 20.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text("Esta es una simulación para la demostración.", color = LinkMuted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(44.dp))
            PrimaryButton("Volver al inicio", onDone, Modifier.height(66.dp))
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SeniorPage(
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(LinkBackground).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        LinkTopBar(onBack = onBack)
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            content = content
        )
    }
}
