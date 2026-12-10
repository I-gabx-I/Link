package com.example.link.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.timeout
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException

class GuardianRepository(
    private val store: ConnectionStore,
    private val auth: AuthRepository,
) {

    private val client = HttpClient(OkHttp) {
        expectSuccess = true
        followRedirects = false
        install(ContentNegotiation) {
            json(Json {
                ignoreUnknownKeys = true
                coerceInputValues = true
                encodeDefaults = true
            })
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 45_000
            // Sin esto OkHttp corta a los 10 s aunque el asistente siga trabajando
            socketTimeoutMillis = 45_000
        }
    }

    suspend fun checkHealth(baseUrl: String): Boolean =
        try {
            client.get("${baseUrl.trimEnd('/')}/") {
                timeout { requestTimeoutMillis = 15_000 }
            }.body<GatewayStatus>().status == "gateway alive"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }

    // Comprueba con la sesión actual que la dirección sea un Gateway que acepta el acceso.
    // Devuelve null si respondió bien, o el motivo. Aquí un 401 no cierra la sesión.
    suspend fun checkAccess(baseUrl: String): String? {
        // Primero sin credenciales: el token solo se envía a algo que responde como el Gateway
        if (!checkHealth(baseUrl)) {
            return "No pude llegar al Gateway de GUARDIAN. Revisa el enlace y que el backend esté encendido."
        }
        if (!auth.isSignedIn) return "Inicia sesión para comprobar y guardar la dirección."

        suspend fun ask(forceRefresh: Boolean) {
            val token = auth.idToken(forceRefresh)
            client.get("${baseUrl.trimEnd('/')}/app/config") {
                bearerAuth(token)
                parameter("install_id", store.installId)
                timeout { requestTimeoutMillis = 15_000 }
            }
        }
        return try {
            try {
                ask(forceRefresh = false)
            } catch (e: ClientRequestException) {
                if (e.response.status != HttpStatusCode.Unauthorized) throw e
                ask(forceRefresh = true)
            }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: ResponseException) {
            if (e.response.status == HttpStatusCode.Unauthorized) "El servidor no aceptó tu sesión."
            else "El Gateway responde, pero no pude comprobar el acceso (${e.response.status.value})."
        } catch (e: Exception) {
            "No pude comprobar el acceso. Revisa la conexión."
        }
    }

    // null si no se pudo consultar a tiempo
    suspend fun isPaused(): Boolean? =
        withTimeoutOrNull(3_000) {
            (getConfig() as? ConfigResult.Success)?.let { it.config.profile.assistantPaused == true }
        }

    suspend fun sendMessage(message: String): AssistantReply =
        callBackend { token ->
            client.post("${store.baseUrl.trimEnd('/')}/app/message") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(AppMessageRequest(store.installId, message))
            }
        }

    // Importa un lote de contactos del teléfono (el Gateway admite hasta 200 por llamada)
    suspend fun importContacts(contacts: List<ImportedContact>): AssistantReply =
        callBackend { token ->
            client.post("${store.baseUrl.trimEnd('/')}/app/contacts/import") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(ContactsImportRequest(store.installId, contacts))
            }
        }

    // Pregunta al asistente cuál de estos NOMBRES de PDF es el que la persona buscó. Nunca se envía contenido.
    suspend fun matchDocument(query: String, names: List<String>): AssistantReply =
        callBackend { token ->
            client.post("${store.baseUrl.trimEnd('/')}/app/document/match") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(DocumentMatchRequest(store.installId, query, names))
            }
        }

    // Sube un PDF del teléfono para que el asistente responda una pregunta sobre él.
    suspend fun sendDocument(question: String, filename: String, bytes: ByteArray): AssistantReply =
        callBackend { token ->
            client.submitFormWithBinaryData(
                url = "${store.baseUrl.trimEnd('/')}/app/document",
                formData = formData {
                    append("install_id", store.installId)
                    append("question", question)
                    append("file", bytes, Headers.build {
                        append(HttpHeaders.ContentType, "application/pdf")
                        // Solo ASCII en el encabezado; el nombre real no hace falta para leer el PDF
                        val safeName = filename.replace(Regex("[^A-Za-z0-9._-]"), "_")
                        append(HttpHeaders.ContentDisposition, "filename=\"$safeName\"")
                    })
                }
            ) {
                bearerAuth(token)
                // Leer un PDF y consultar al LLM tarda más que un mensaje normal
                timeout {
                    requestTimeoutMillis = 100_000
                    socketTimeoutMillis = 100_000
                }
            }
        }

    // Configuración del cuidador. El servidor es quien valida; la app solo muestra sus mensajes.
    suspend fun getConfig(): ConfigResult =
        callConfig { token ->
            client.get("${store.baseUrl.trimEnd('/')}/app/config") {
                bearerAuth(token)
                parameter("install_id", store.installId)
            }
        }

    suspend fun saveConfig(profile: ProfileConfig, services: List<ServiceUpdate>): ConfigResult =
        callConfig { token ->
            client.put("${store.baseUrl.trimEnd('/')}/app/config") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(ConfigUpdateRequest(store.installId, profile, services))
            }
        }

    suspend fun setPaused(paused: Boolean): ConfigResult =
        callConfig { token ->
            client.put("${store.baseUrl.trimEnd('/')}/app/config") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(PauseUpdateRequest(store.installId, PauseProfile(paused)))
            }
        }

    suspend fun listContacts(
        important: Boolean? = null,
        query: String = "",
        offset: Int = 0,
        limit: Int = 200,
    ): ApiResult<ContactsPage> =
        callApi { token ->
            client.get("${store.baseUrl.trimEnd('/')}/app/contacts") {
                bearerAuth(token)
                parameter("install_id", store.installId)
                parameter("important", important)
                parameter("q", query)
                parameter("offset", offset)
                parameter("limit", limit)
            }
        }

    suspend fun addContact(name: String, phone: String, relation: String): ApiResult<ContactChange> =
        callApi { token ->
            client.post("${store.baseUrl.trimEnd('/')}/app/contacts") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(NewContactRequest(store.installId, name, phone, relation))
            }
        }

    suspend fun setImportant(id: String, important: Boolean): ApiResult<ContactChange> =
        callApi { token ->
            client.patch("${store.baseUrl.trimEnd('/')}/app/contacts/$id") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(ImportantRequest(store.installId, important))
            }
        }

    suspend fun deleteContact(id: String): ApiResult<ContactChange> =
        callApi { token ->
            client.delete("${store.baseUrl.trimEnd('/')}/app/contacts/$id") {
                bearerAuth(token)
                parameter("install_id", store.installId)
            }
        }

    suspend fun getActivity(limit: Int): ApiResult<ActivityPage> =
        callApi { token ->
            client.get("${store.baseUrl.trimEnd('/')}/app/activity") {
                bearerAuth(token)
                parameter("install_id", store.installId)
                parameter("limit", limit)
            }
        }

    private suspend inline fun <reified T : ApiResponse> callApi(
        noinline request: suspend (String) -> HttpResponse,
    ): ApiResult<T> =
        try {
            val body = authorized(request).body<T>()
            if (body.type == ReplyType.DENIED) ApiResult.Failure(body.reply) else ApiResult.Success(body)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ResponseException) {
            val body = runCatching { e.response.body<ValidationBody>() }.getOrDefault(ValidationBody())
            val message = if (e.response.status == HttpStatusCode.Unauthorized) SESSION_EXPIRED_MESSAGE
            else body.reply.ifBlank { "El servidor rechazó la solicitud (${e.response.status.value})." }
            ApiResult.Failure(message, body.errors)
        } catch (e: Exception) {
            ApiResult.Failure("No pude conectar con el asistente. Revisa la conexión.")
        }

    // Un 401 puede ser un token viejo: se pide uno nuevo y se reintenta una sola vez
    private suspend fun authorized(request: suspend (String) -> HttpResponse): HttpResponse {
        try {
            return request(auth.idToken(forceRefresh = false))
        } catch (e: ClientRequestException) {
            if (e.response.status != HttpStatusCode.Unauthorized) throw e
        }
        try {
            return request(auth.idToken(forceRefresh = true))
        } catch (e: ClientRequestException) {
            if (e.response.status == HttpStatusCode.Unauthorized) auth.expireSession()
            throw e
        }
    }

    private suspend fun callConfig(request: suspend (String) -> HttpResponse): ConfigResult =
        try {
            ConfigResult.Success(authorized(request).body())
        } catch (e: CancellationException) {
            throw e
        } catch (e: ClientRequestException) {
            when (e.response.status.value) {
                401 -> ConfigResult.Failure(SESSION_EXPIRED_MESSAGE)
                422 -> {
                    val body = runCatching { e.response.body<ValidationBody>() }.getOrDefault(ValidationBody())
                    ConfigResult.Invalid(body.reply.ifBlank { "Revisa los datos marcados." }, body.errors)
                }
                else -> ConfigResult.Failure("El servidor rechazó la solicitud (${e.response.status.value}).")
            }
        } catch (e: Exception) {
            ConfigResult.Failure("No pude conectar con el asistente. Revisa la conexión; lo que escribiste no se perdió.", connection = true)
        }

    // Unifica cómo se traducen los errores de red a una respuesta que la pantalla pueda mostrar.
    private suspend fun callBackend(request: suspend (String) -> HttpResponse): AssistantReply =
        try {
            authorized(request).body()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ClientRequestException) {
            val code = e.response.status.value
            if (code == 401) {
                AssistantReply(ReplyType.ERROR, SESSION_EXPIRED_MESSAGE)
            } else {
                AssistantReply(ReplyType.ERROR, "El servidor rechazó la solicitud ($code).")
            }
        } catch (e: Exception) {
            AssistantReply(ReplyType.ERROR, "No pude conectar con el asistente. Revisa la conexión.", connectionError = true)
        }
}

@Serializable
private data class GatewayStatus(val status: String)
