package com.example.link.ui.screens.notes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.link.ui.components.LinkCard
import com.example.link.ui.components.LinkTopBar
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.theme.LinkMuted

@Composable
fun NotesScreen(viewModel: NotesViewModel, onBack: () -> Unit, onCheckConnection: () -> Unit) {
    val state by viewModel.state.collectAsState()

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
            Text("Mis notas", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Lo que le pediste al asistente que anotara.",
                color = LinkMuted,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(20.dp))

            when {
                state.loading -> Text("Cargando tus notas…", style = MaterialTheme.typography.bodyLarge)
                state.notes.isEmpty() -> Text(
                    state.message ?: "Todavía no tienes notas guardadas.",
                    style = MaterialTheme.typography.bodyLarge
                )
                else -> state.notes.forEach { note ->
                    LinkCard { Text(note, style = MaterialTheme.typography.bodyLarge) }
                    Spacer(Modifier.height(10.dp))
                }
            }

            Spacer(Modifier.height(14.dp))
            SecondaryButton("Actualizar", viewModel::load)
            if (state.connectionError) {
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Revisar conexión", onCheckConnection)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
