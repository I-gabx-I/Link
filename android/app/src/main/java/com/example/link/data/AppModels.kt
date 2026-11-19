package com.example.link.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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