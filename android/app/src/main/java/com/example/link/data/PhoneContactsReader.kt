package com.example.link.data

import android.content.Context
import android.provider.ContactsContract.CommonDataKinds.Phone

data class PhoneContact(val id: Long, val name: String, val phone: String)

// Lee la agenda del teléfono con ContactsContract. Requiere el permiso READ_CONTACTS.
class PhoneContactsReader(context: Context) {

    private val resolver = context.applicationContext.contentResolver

    // Un contacto por persona: si tiene varios números se queda con el móvil o, si no hay, el primero.
    fun readAll(): List<PhoneContact> {
        val cursor = resolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME, Phone.NUMBER, Phone.TYPE),
            null,
            null,
            "${Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC"
        ) ?: return emptyList()

        // contacto -> (nombre, número elegido, ¿el elegido es móvil?)
        val chosen = LinkedHashMap<Long, Triple<String, String, Boolean>>()
        cursor.use {
            while (it.moveToNext()) {
                val id = it.getLong(0)
                val name = it.getString(1)?.trim().orEmpty()
                val number = it.getString(2)?.trim().orEmpty()
                if (name.isEmpty() || number.isEmpty()) continue
                val isMobile = it.getInt(3) == Phone.TYPE_MOBILE
                val current = chosen[id]
                if (current == null || (!current.third && isMobile)) {
                    chosen[id] = Triple(name, number, isMobile)
                }
            }
        }
        return chosen.map { (id, value) -> PhoneContact(id, value.first, value.second) }
    }
}
