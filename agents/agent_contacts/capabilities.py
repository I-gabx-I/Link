CAPABILITIES = {
    "contact_add": {
        "description": "Guarda o actualiza un contacto (nombre, teléfono y/o usuario de Telegram). P3.",
        "params": ["name", "phone", "telegram_username"]
    },
    "contact_import": {
        "description": "Importa en lote la agenda del teléfono (nombre y teléfono). Volver a importar actualiza sin duplicar y conserva el usuario de Telegram. La llama el Orchestrator desde /contacts/import, no el LLM. P3.",
        "params": ["contacts: lista de {name, phone}"]
    },
    "contact_list": {
        "description": "Lista los contactos guardados del usuario. P3.",
        "params": []
    },
    "contact_resolve": {
        "description": "Interna: la usa el Orchestrator para obtener el teléfono o usuario de Telegram de un contacto. Coincidencia exacta primero; si no, por nombre que contenga lo pedido (si hay varios devuelve la lista en `ambiguous`). No la elige el LLM. P3.",
        "params": ["name"]
    }
}
