package com.example.link.ui.screens.start

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.link.ui.components.LinkLogo
import com.example.link.ui.components.PrimaryButton
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.screens.setup.ConfigPhase
import com.example.link.ui.screens.setup.ConfigViewModel
import com.example.link.ui.theme.LinkBackground
import com.example.link.ui.theme.LinkBlue
import com.example.link.ui.theme.LinkMuted

/**
 * Pantalla de arranque con sesión iniciada: consulta GET /app/config para decidir a dónde ir.
 * `setup_completed = true` → inicio según `usage_mode`; si no → configuración inicial.
 * Sin conexión, usa la copia local de `setup_completed` (si ya se configuró alguna vez) o deja reintentar.
 */
@Composable
fun StartScreen(
    config: ConfigViewModel,
    setupCompletedBefore: Boolean,
    onSetupNeeded: () -> Unit,
    onReady: () -> Unit,
    onLogout: () -> Unit,
    onCheckConnection: () -> Unit,
) {
    val state by config.state.collectAsState()
    LaunchedEffect(Unit) { config.load() }
    LaunchedEffect(state.phase) {
        when (state.phase) {
            ConfigPhase.Ready -> if (state.setupCompleted) onReady() else onSetupNeeded()
            ConfigPhase.LoadFailed -> if (setupCompletedBefore) onReady()
            ConfigPhase.Loading -> Unit
        }
    }
    Column(
        Modifier.fillMaxSize().background(LinkBackground).statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        LinkLogo()
        Spacer(Modifier.height(32.dp))
        if (state.phase == ConfigPhase.LoadFailed && !setupCompletedBefore) {
            Text("No pude cargar tu configuración", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(state.loadError.orEmpty(), color = LinkMuted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            PrimaryButton("Reintentar", { config.load() })
            if (state.connectionError) {
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Revisar conexión", onCheckConnection)
            }
            Spacer(Modifier.height(10.dp))
            SecondaryButton("Cerrar sesión", onLogout)
        } else {
            CircularProgressIndicator(color = LinkBlue)
            Spacer(Modifier.height(16.dp))
            Text("Cargando tu configuración…", color = LinkMuted)
        }
    }
}
