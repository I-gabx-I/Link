package com.example.link.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.link.GuardianApplication
import com.example.link.ui.screens.assistant.AssistantScreen
import com.example.link.ui.screens.assistant.AssistantViewModel
import com.example.link.voice.AndroidSpeechEngine
import com.example.link.voice.AndroidTextSpeaker
import com.example.link.ui.screens.caregiver.ActivityViewModel
import com.example.link.ui.screens.caregiver.DashboardScreen
import com.example.link.ui.screens.caregiver.PauseAssistantScreen
import com.example.link.ui.screens.caregiver.ReturnShortcutScreen
import com.example.link.ui.screens.caregiver.SettingsScreen
import com.example.link.ui.screens.connection.ConnectionScreen
import com.example.link.ui.screens.connection.ConnectionViewModel
import com.example.link.ui.screens.contacts.AllContactsScreen
import com.example.link.ui.screens.contacts.AllContactsViewModel
import com.example.link.ui.screens.contacts.ContactsViewModel
import com.example.link.ui.screens.documents.DocumentsScreen
import com.example.link.ui.screens.documents.DocumentsViewModel
import com.example.link.ui.screens.games.GamesScreen
import com.example.link.ui.screens.games.GameDestination
import com.example.link.ui.screens.login.LoginScreen
import com.example.link.ui.screens.notes.NotesScreen
import com.example.link.ui.screens.notes.NotesViewModel
import com.example.link.ui.screens.login.LoginViewModel
import com.example.link.ui.screens.senior.ListeningScreen
import com.example.link.ui.screens.senior.SeniorHomeScreen
import com.example.link.ui.screens.setup.AccountTypeScreen
import com.example.link.ui.screens.setup.AppsScreen
import com.example.link.ui.screens.setup.AppsSettingsScreen
import com.example.link.ui.screens.setup.CompleteScreen
import com.example.link.ui.screens.setup.ContactsImportViewModel
import com.example.link.ui.screens.setup.ConfigErrorTarget
import com.example.link.ui.screens.setup.ConfigViewModel
import com.example.link.ui.screens.setup.ContactsScreen
import com.example.link.ui.screens.setup.ContactsSettingsScreen
import com.example.link.ui.screens.setup.PermissionsScreen
import com.example.link.ui.screens.setup.PermissionsSettingsScreen
import com.example.link.ui.screens.setup.SeniorDataScreen
import com.example.link.ui.screens.setup.SeniorDataSettingsScreen
import com.example.link.ui.screens.setup.UsageModeSettingsScreen
import com.example.link.ui.screens.start.StartScreen

private object Routes {
    const val Login = "auth/login"
    const val Start = "start"
    const val AccountType = "setup/account-type"
    const val SeniorData = "setup/senior-data"
    const val Contacts = "setup/contacts"
    const val Apps = "setup/apps"
    const val Permissions = "setup/permissions"
    const val Complete = "setup/complete"
    const val Dashboard = "caregiver/dashboard"
    const val Settings = "caregiver/settings"
    const val Pause = "caregiver/pause"
    const val SettingsContacts = "caregiver/settings/contacts"
    const val SettingsSeniorData = "caregiver/settings/senior-data"
    const val SettingsApps = "caregiver/settings/apps"
    const val SettingsPermissions = "caregiver/settings/permissions"
    const val SettingsUsageMode = "caregiver/settings/usage-mode"
    const val Connection = "caregiver/settings/connection"
    // Se llega desde un error de conexión; {retry} = "config" reintenta la carga al guardar, "none" solo vuelve
    const val ConnectionCheck = "connection/check/{retry}"
    const val Documents = "caregiver/settings/documents"
    const val ReturnShortcut = "caregiver/settings/return"
    const val Assistant = "senior/assistant"
    const val Notes = "senior/notes"
    const val Games = "senior/games/{game}"
    const val SeniorHome = "senior/home"
    const val AllContacts = "contacts/all"
    const val Listening = "senior/listening"
}

@Composable
fun LinkApp(navController: NavHostController = rememberNavController()) {
    val app = LocalContext.current.applicationContext as GuardianApplication
    // Un solo ViewModel de configuración para todo el flujo y las pantallas de Configuración
    val config: ConfigViewModel = viewModel { ConfigViewModel(app.repository, app.connectionStore) }
    val configState by config.state.collectAsState()
    val contacts: ContactsViewModel = viewModel { ContactsViewModel(app.repository) }
    val seniorName = configState.callName.ifBlank { "tu familiar" }
    // Con sesión iniciada se pasa por Start, que consulta si la configuración ya se completó
    val startDestination = remember {
        if (app.authRepository.isSignedIn) Routes.Start else Routes.Login
    }
    // Abre "Conexión del asistente" desde un error. Con retry = "config", al guardar una dirección que
    // responde se vuelve y se reintenta GET /app/config.
    val checkConnection: (String) -> Unit = { retry -> navController.navigate("connection/check/$retry") }
    val goToLogin = {
        config.reset()
        contacts.reset()
        app.connectionStore.setupCompleted = false
        app.connectionStore.personalMode = false
        app.connectionStore.assistantPaused = false
        navController.navigate(Routes.Login) {
            popUpTo(navController.graph.id) { inclusive = true }
        }
    }
    val logout = {
        app.authRepository.signOut()
        goToLogin()
    }
    val sessionExpired by app.authRepository.sessionExpired.collectAsState()
    LaunchedEffect(sessionExpired) {
        if (sessionExpired) goToLogin()
    }

    // Uso personal: se vive en la pantalla de uso diario; con cuidador, en el panel
    val homeRoute = { if (config.state.value.forSelf) Routes.SeniorHome else Routes.Dashboard }

    NavHost(navController = navController, startDestination = startDestination) {
        composable(Routes.Login) {
            val loginViewModel: LoginViewModel = viewModel { LoginViewModel(app.authRepository) }
            LoginScreen(
                viewModel = loginViewModel,
                onLoggedIn = {
                    navController.navigate(Routes.Start) {
                        popUpTo(Routes.Login) { inclusive = true }
                    }
                },
                onCheckConnection = { checkConnection("none") }
            )
        }
        composable(Routes.Start) {
            StartScreen(
                config = config,
                setupCompletedBefore = app.connectionStore.setupCompleted,
                onSetupNeeded = {
                    navController.navigate(Routes.AccountType) { popUpTo(Routes.Start) { inclusive = true } }
                },
                onReady = {
                    navController.navigate(homeRoute()) { popUpTo(Routes.Start) { inclusive = true } }
                },
                onLogout = { logout() },
                onCheckConnection = { checkConnection("config") }
            )
        }
        composable(Routes.AccountType) {
            AccountTypeScreen(config = config, onContinue = { navController.navigate(Routes.SeniorData) })
        }
        composable(Routes.SeniorData) {
            SeniorDataScreen(
                config = config,
                onBack = { navController.popBackStack() },
                onContinue = { navController.navigate(Routes.Contacts) }
            )
        }
        composable(Routes.Contacts) {
            ContactsScreen(
                config = config,
                contacts = contacts,
                importViewModel = viewModel { newImportViewModel(app, config, contacts) },
                onViewAll = { navController.navigateSingle(Routes.AllContacts) },
                onBack = { navController.popBackStack() },
                onContinue = { navController.navigate(Routes.Apps) }
            )
        }
        composable(Routes.Apps) {
            AppsScreen(
                config = config,
                onBack = { navController.popBackStack() },
                onContinue = { navController.navigate(Routes.Permissions) }
            )
        }
        composable(Routes.Permissions) {
            PermissionsScreen(
                config = config,
                onBack = { navController.popBackStack() },
                onContinue = { navController.navigate(Routes.Complete) }
            )
        }
        composable(Routes.Complete) {
            CompleteScreen(
                config = config,
                onCheckConnection = { checkConnection("none") },
                onBack = { navController.popBackStack() },
                onFinish = {
                    // PUT /app/config con setup_completed = true. Si el servidor rechaza datos (422),
                    // se vuelve a la pantalla que corresponde, con los mensajes del servidor.
                    config.save(
                        completeSetup = true,
                        onSaved = {
                            navController.navigate(homeRoute()) {
                                popUpTo(Routes.AccountType) { inclusive = true }
                            }
                        },
                        onInvalid = { target ->
                            when (target) {
                                ConfigErrorTarget.SeniorData -> navController.popBackStack(Routes.SeniorData, inclusive = false)
                                ConfigErrorTarget.Apps -> navController.popBackStack(Routes.Apps, inclusive = false)
                            }
                        }
                    )
                }
            )
        }
        composable(Routes.Dashboard) {
            val activityViewModel: ActivityViewModel = viewModel { ActivityViewModel(app.repository) }
            val activityState by activityViewModel.state.collectAsState()
            val contactsState by contacts.state.collectAsState()
            val refresh = {
                config.refreshPause()
                contacts.load()
                activityViewModel.load()
            }
            LifecycleResumeEffect(Unit) {
                refresh()
                onPauseOrDispose {}
            }
            DashboardScreen(
                seniorName = seniorName,
                paused = configState.paused,
                activity = activityState,
                contacts = contactsState,
                services = configState.services,
                onRefresh = refresh,
                onSettings = { navController.navigateSingle(Routes.Settings) },
                onPause = { navController.navigateSingle(Routes.Pause) },
                onSeniorMode = { navController.navigateSingle(Routes.SeniorHome) }
            )
        }
        composable(Routes.Settings) {
            RefreshPauseOnResume(config)
            SettingsScreen(
                seniorName = seniorName,
                personal = configState.forSelf,
                paused = configState.paused,
                onBack = { navController.popBackStack() },
                onUsageMode = { navController.navigate(Routes.SettingsUsageMode) },
                onDashboard = { navController.returnTo(Routes.Dashboard) },
                onPause = { navController.navigateSingle(Routes.Pause) },
                onContacts = { navController.navigate(Routes.SettingsContacts) },
                onSeniorData = { navController.navigate(Routes.SettingsSeniorData) },
                onApps = { navController.navigate(Routes.SettingsApps) },
                onPermissions = { navController.navigate(Routes.SettingsPermissions) },
                onSeniorMode = { navController.navigateSingle(Routes.SeniorHome) },
                onConnection = { navController.navigate(Routes.Connection) },
                onDocuments = { navController.navigate(Routes.Documents) },
                onReturnShortcut = { navController.navigate(Routes.ReturnShortcut) },
                onLogout = { logout() }
            )
        }
        composable(Routes.Connection) {
            val connectionViewModel: ConnectionViewModel = viewModel {
                ConnectionViewModel(app.connectionStore, app.repository)
            }
            ConnectionScreen(viewModel = connectionViewModel, onBack = { navController.popBackStack() })
        }
        composable(
            Routes.ConnectionCheck,
            arguments = listOf(androidx.navigation.navArgument("retry") { type = androidx.navigation.NavType.StringType })
        ) { entry ->
            val retry = entry.arguments?.getString("retry")
            val connectionViewModel: ConnectionViewModel = viewModel {
                ConnectionViewModel(app.connectionStore, app.repository)
            }
            ConnectionScreen(
                viewModel = connectionViewModel,
                onBack = { navController.popBackStack() },
                onSaved = {
                    navController.popBackStack()
                    if (retry == "config") config.load()
                }
            )
        }
        composable(Routes.Documents) {
            val documentsViewModel: DocumentsViewModel = viewModel { DocumentsViewModel(app.documentsStore) }
            DocumentsScreen(viewModel = documentsViewModel, onBack = { navController.popBackStack() })
        }
        composable(Routes.ReturnShortcut) {
            ReturnShortcutScreen(app.returnShortcut, onBack = { navController.popBackStack() })
        }
        composable(Routes.Pause) {
            PauseAssistantScreen(
                config = config,
                seniorName = seniorName,
                onBack = { navController.popBackStack() },
                onDashboard = { navController.returnTo(Routes.Dashboard) },
                onSettings = { navController.navigateSingle(Routes.Settings) },
                onCheckConnection = { checkConnection("config") }
            )
        }
        composable(Routes.SettingsContacts) {
            ContactsSettingsScreen(
                config = config,
                contacts = contacts,
                importViewModel = viewModel { newImportViewModel(app, config, contacts) },
                onViewAll = { navController.navigateSingle(Routes.AllContacts) },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.SettingsSeniorData) {
            SeniorDataSettingsScreen(config = config, onBack = { navController.popBackStack() }, onCheckConnection = { checkConnection("config") })
        }
        composable(Routes.SettingsApps) {
            AppsSettingsScreen(config = config, onBack = { navController.popBackStack() }, onCheckConnection = { checkConnection("config") })
        }
        composable(Routes.SettingsPermissions) {
            PermissionsSettingsScreen(config = config, onBack = { navController.popBackStack() }, onCheckConnection = { checkConnection("config") })
        }
        composable(Routes.SettingsUsageMode) {
            val previous = remember { config.state.value.forSelf }
            UsageModeSettingsScreen(
                config = config,
                onBack = { navController.popBackStack() },
                onModeSaved = {
                    if (config.state.value.forSelf == previous) {
                        navController.popBackStack()
                    } else {
                        navController.navigate(homeRoute()) { popUpTo(navController.graph.id) { inclusive = true } }
                    }
                },
                onCheckConnection = { checkConnection("config") }
            )
        }
        composable(Routes.AllContacts) {
            val allContactsViewModel: AllContactsViewModel = viewModel { AllContactsViewModel(app.repository) }
            AllContactsScreen(viewModel = allContactsViewModel, onBack = { navController.popBackStack() })
        }
        composable(Routes.SeniorHome) {
            RefreshPauseOnResume(config)
            val contactsState by contacts.state.collectAsState()
            LaunchedEffect(Unit) { contacts.load() }
            SeniorHomeScreen(
                exampleContact = contactsState.important.firstOrNull()?.name,
                name = configState.callName,
                onListen = { navController.navigate(Routes.Listening) },
                onWrite = { navController.navigate(Routes.Assistant) },
                onNotes = { navController.navigate(Routes.Notes) },
                accessLabel = if (configState.forSelf) "Ajustes" else "Cuidador",
                onAccess = {
                    if (configState.forSelf) navController.navigateSingle(Routes.Settings)
                    else navController.returnTo(Routes.Dashboard)
                },
                paused = configState.paused,
                pausedHint = if (configState.forSelf) "Puedes reactivarlo en Ajustes." else "Tu cuidador puede reactivarlo.",
                onGames = { navController.openGame(GameDestination.CATALOG) }
            )
        }
        composable(Routes.Games, arguments = listOf(navArgument("game") { type = NavType.StringType })) { entry ->
            val requested = entry.arguments?.getString("game")
            val game = GameDestination.entries.firstOrNull { it.id == requested } ?: GameDestination.CATALOG
            GamesScreen(game, onHome = { navController.returnTo(Routes.SeniorHome) })
        }
        composable(Routes.Assistant) {
            val assistantViewModel: AssistantViewModel = viewModel { newAssistantViewModel(app) }
            ObserveGameRequests(assistantViewModel, navController)
            AssistantScreen(
                viewModel = assistantViewModel,
                onBack = { navController.popBackStack() },
                onCheckConnection = { checkConnection("none") }
            )
        }
        composable(Routes.Notes) {
            val notesViewModel: NotesViewModel = viewModel { NotesViewModel(app.repository) }
            NotesScreen(
                viewModel = notesViewModel,
                onBack = { navController.popBackStack() },
                onCheckConnection = { checkConnection("none") }
            )
        }
        composable(Routes.Listening) {
            val assistantViewModel: AssistantViewModel = viewModel { newAssistantViewModel(app) }
            ObserveGameRequests(assistantViewModel, navController)
            ListeningScreen(
                viewModel = assistantViewModel,
                onBack = { navController.popBackStack() },
                onCheckConnection = { checkConnection("none") },
                // Sin voz disponible se pasa a escribir, sin dejar la pantalla de voz en la pila
                onWrite = {
                    navController.navigate(Routes.Assistant) { popUpTo(Routes.Listening) { inclusive = true } }
                }
            )
        }
    }
}

// Al entrar a la pantalla o volver a la app se consulta si el asistente sigue en pausa
@Composable
private fun RefreshPauseOnResume(config: ConfigViewModel) {
    LifecycleResumeEffect(Unit) {
        config.refreshPause()
        onPauseOrDispose {}
    }
}

private fun newImportViewModel(app: GuardianApplication, config: ConfigViewModel, contacts: ContactsViewModel) =
    ContactsImportViewModel(app.phoneContactsReader, app.repository) { count ->
        config.onContactsImported(count)
        contacts.load()
    }

@Composable
private fun ObserveGameRequests(viewModel: AssistantViewModel, navController: NavHostController) {
    LaunchedEffect(viewModel, navController) {
        viewModel.gameRequests.collect { game -> navController.openGame(game) }
    }
}

private fun NavHostController.openGame(game: GameDestination) = navigateSingle("senior/games/${game.id}")


// Cada pantalla de asistente (escrita o de voz) tiene su propio motor de voz, que se libera al salir
private fun newAssistantViewModel(app: GuardianApplication) = AssistantViewModel(
    repository = app.repository,
    deviceActions = app.deviceActions,
    speech = AndroidSpeechEngine(app),
    speaker = AndroidTextSpeaker(app),
    isPaused = { app.repository.isPaused() ?: app.connectionStore.assistantPaused },
)

private fun NavHostController.navigateSingle(route: String) {
    navigate(route) { launchSingleTop = true }
}

private fun NavHostController.returnTo(route: String) {
    if (!popBackStack(route, inclusive = false)) {
        navigate(route) { launchSingleTop = true }
    }
}
