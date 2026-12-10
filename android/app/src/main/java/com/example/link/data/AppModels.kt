package com.example.link.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
data class AppMessageRequest(
    @SerialName("install_id") val installId: String,
    val message: String,
)

@Serializable
enum class ReplyType {
    @SerialName("confirmation") CONFIRMATION,
    @SerialName("result") RESULT,
    @SerialName("denied") DENIED,
    @SerialName("info") INFO,
    @SerialName("error") ERROR,
    // El backend le pide al teléfono que haga algo (buscar un PDF, linterna, cámara).
    @SerialName("device_action") DEVICE_ACTION,
}

@Serializable
data class AssistantReply(
    val type: ReplyType = ReplyType.ERROR,
    val reply: String = "",
    val summary: String? = null,
    @SerialName("action_url") val actionUrl: String? = null,
    val action: String? = null,
    val params: Map<String, String> = emptyMap(),
    // Solo en la respuesta de /app/contacts/import
    val imported: Int = 0,
    val skipped: Int = 0,
    // Lo pone la app (no viene del servidor): no se pudo llegar al backend, así que conviene revisar la dirección
    @Transient val connectionError: Boolean = false,
    // Solo en la respuesta de /app/document/match: el nombre de PDF que eligió el asistente (o null)
    val match: String? = null,
    // Lo pone la app: PDF recientes para "¿Es alguno de estos?" (al tocar uno, sigue con la misma pregunta)
    @Transient val suggestions: List<String> = emptyList(),
)

@Serializable
data class DocumentMatchRequest(
    @SerialName("install_id") val installId: String,
    val query: String,
    val names: List<String>,
)

@Serializable
data class ImportedContact(
    val name: String,
    val phone: String,
)

@Serializable
data class ContactsImportRequest(
    @SerialName("install_id") val installId: String,
    val contacts: List<ImportedContact>,
)

// ---- Contactos (/app/contacts) ----

// Respuestas que traen "type"/"reply": un servicio desactivado llega como type = "denied"
interface ApiResponse {
    val type: ReplyType
    val reply: String
}

@Serializable
data class Contact(
    val id: String,
    val name: String,
    val relation: String = "",
    val important: Boolean = false,
    val channels: List<String> = emptyList(),
)

@Serializable
data class ContactsPage(
    override val type: ReplyType = ReplyType.RESULT,
    override val reply: String = "",
    val contacts: List<Contact> = emptyList(),
    val total: Int = 0,
    @SerialName("total_all") val totalAll: Int = 0,
) : ApiResponse

@Serializable
data class ContactChange(
    override val type: ReplyType = ReplyType.RESULT,
    override val reply: String = "",
) : ApiResponse

@Serializable
data class NewContactRequest(
    @SerialName("install_id") val installId: String,
    val name: String,
    val phone: String,
    val relation: String,
)

@Serializable
data class ImportantRequest(
    @SerialName("install_id") val installId: String,
    val important: Boolean,
)

// ---- Actividad (/app/activity) ----

@Serializable
data class ActivityEvent(
    val tool: String,
    val status: String,
    val description: String,
    val timestamp: Long, // milisegundos desde epoch
)

@Serializable
data class TodayCounts(val consultas: Int = 0, val bloqueadas: Int = 0)

@Serializable
data class ActivityPage(
    override val type: ReplyType = ReplyType.RESULT,
    override val reply: String = "",
    val events: List<ActivityEvent> = emptyList(),
    val today: TodayCounts = TodayCounts(),
) : ApiResponse

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Failure(val message: String, val errors: Map<String, String> = emptyMap()) : ApiResult<Nothing>
}

// ---- Configuración del cuidador (GET/PUT /app/config) ----

@Serializable
data class ProfileConfig(
    @SerialName("senior_name") val seniorName: String = "",
    @SerialName("preferred_name") val preferredName: String = "",
    @SerialName("setup_completed") val setupCompleted: Boolean = false,
    @SerialName("usage_mode") val usageMode: String = USAGE_CAREGIVER,
    // null al guardar el resto de la configuración: la pausa no cambia
    @SerialName("assistant_paused") val assistantPaused: Boolean? = null,
)

// Un servicio del catálogo del servidor: la app no tiene la lista escrita, la dibuja con esto.
@Serializable
data class ServiceConfig(
    val id: String,
    val nombre: String,
    val descripcion: String = "",
    val motivo: String = "", // por qué siempre pide confirmación (solo si mode_locked)
    val enabled: Boolean = true,
    val mode: String = MODE_AUTO,
    @SerialName("mode_locked") val modeLocked: Boolean = false,
)

@Serializable
data class CaregiverConfig(
    val profile: ProfileConfig = ProfileConfig(),
    val services: List<ServiceConfig> = emptyList(),
    val avisos: List<String> = emptyList(),
)

@Serializable
data class PauseProfile(@SerialName("assistant_paused") val assistantPaused: Boolean)

@Serializable
data class PauseUpdateRequest(
    @SerialName("install_id") val installId: String,
    val profile: PauseProfile,
)

@Serializable
data class ServiceUpdate(val id: String, val enabled: Boolean, val mode: String)

@Serializable
data class ConfigUpdateRequest(
    @SerialName("install_id") val installId: String,
    val profile: ProfileConfig,
    val services: List<ServiceUpdate>,
)

// Cuerpo de un 422: mensajes en español, campo por campo (senior_name, preferred_name, services.<id>…)
@Serializable
data class ValidationBody(
    val reply: String = "",
    val errors: Map<String, String> = emptyMap(),
)

const val USAGE_PERSONAL = "personal"
const val USAGE_CAREGIVER = "caregiver"

const val MODE_AUTO = "auto"
const val MODE_CONFIRM = "confirm"

sealed interface ConfigResult {
    data class Success(val config: CaregiverConfig) : ConfigResult
    // El servidor rechazó los datos (422)
    data class Invalid(val message: String, val errors: Map<String, String>) : ConfigResult
    // Sin conexión, sesión vencida u otro fallo: lo ingresado no se pierde
    // connection = true cuando no se pudo llegar al backend (dirección vieja, sin red)
    data class Failure(val message: String, val connection: Boolean = false) : ConfigResult
}
