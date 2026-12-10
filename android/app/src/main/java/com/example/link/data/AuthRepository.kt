package com.example.link.data

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.link.R
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

const val SESSION_EXPIRED_MESSAGE = "Tu sesión venció. Entrá de nuevo."

class AuthRepository(
    context: Context,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) {
    private val credentialManager = CredentialManager.create(context.applicationContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _sessionExpired = MutableStateFlow(false)
    val sessionExpired: StateFlow<Boolean> = _sessionExpired.asStateFlow()

    val isSignedIn: Boolean
        get() = auth.currentUser != null

    // El token solo viaja en el encabezado Authorization; nunca se registra
    suspend fun idToken(forceRefresh: Boolean): String {
        val user = auth.currentUser
        if (user != null) {
            try {
                user.getIdToken(forceRefresh).await().token?.let { return it }
            } catch (e: FirebaseAuthInvalidUserException) {
                // Cuenta borrada o deshabilitada: cae en la sesion vencida
            }
        }
        expireSession()
        error(SESSION_EXPIRED_MESSAGE)
    }

    fun expireSession() {
        _sessionExpired.value = true
        signOut()
    }

    // La pantalla de login muestra el aviso una sola vez
    fun consumeSessionExpired(): Boolean = _sessionExpired.value.also { _sessionExpired.value = false }

    suspend fun signIn(email: String, password: String): String? =
        runAuth { auth.signInWithEmailAndPassword(email.trim(), password).await() }

    suspend fun register(email: String, password: String): String? =
        runAuth { auth.createUserWithEmailAndPassword(email.trim(), password).await() }

    // Devuelve null tambien si la persona cancela: en ese caso isSignedIn sigue en false.
    suspend fun signInWithGoogle(activityContext: Context): String? =
        try {
            val option = GetGoogleIdOption.Builder()
                .setServerClientId(activityContext.getString(R.string.default_web_client_id))
                .setFilterByAuthorizedAccounts(false)
                .build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val credential = credentialManager.getCredential(activityContext, request).credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                null
            } else {
                GOOGLE_ERROR
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            null
        } catch (e: NoCredentialException) {
            "No hay una cuenta de Google en este teléfono. Agregá una en Ajustes o entrá con correo."
        } catch (e: Exception) {
            GOOGLE_ERROR
        }

    // clearCredentialState permite elegir otra cuenta de Google la próxima vez
    fun signOut() {
        auth.signOut()
        scope.launch { runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) } }
    }

    // Devuelve null si salio bien, o un mensaje de error entendible.
    private suspend fun runAuth(block: suspend () -> Unit): String? =
        try {
            block()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthWeakPasswordException) {
            "La contraseña debe tener al menos 6 caracteres."
        } catch (e: FirebaseAuthUserCollisionException) {
            "Ya existe una cuenta con ese correo."
        } catch (e: FirebaseAuthInvalidUserException) {
            "Correo o contraseña incorrectos."
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            "Revisa el correo y la contraseña."
        } catch (e: Exception) {
            "No pude conectar con el servicio de cuentas. Revisa tu internet."
        }

    private companion object {
        const val GOOGLE_ERROR = "No pude iniciar sesión con Google. Intentá de nuevo."
    }
}

// Convierte un Task de Firebase en una funcion suspend.
private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
}