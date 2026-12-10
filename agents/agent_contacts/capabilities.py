CAPABILITIES = {
    "contact_add": {
        "description": "Guarda o actualiza un contacto (nombre, teléfono y/o usuario de Telegram).",
        "params": ["name", "phone", "telegram_username"]
    },
    "contact_import": {
        "description": "Importa en lote la agenda del teléfono (nombre y teléfono). Volver a importar actualiza sin duplicar y conserva el usuario de Telegram. La llama el Orchestrator desde /contacts/import, no el LLM.",
        "params": ["contacts: lista de {name, phone}"]
    },
    "contact_list": {
        "description": "Lista los contactos guardados del usuario.",
        "params": []
    },
    "contact_resolve": {
        "description": "Interna: la usa el Orchestrator para obtener el teléfono o usuario de Telegram de un contacto. Coincidencia exacta primero; si no, por nombre que contenga lo pedido (si hay varios devuelve la lista en `ambiguous`). No la elige el LLM.",
        "params": ["name"]
    },
    "contact_book_list": {
        "description": "Interna: lista para la app, con búsqueda, filtro de importantes y paginación.",
        "params": ["important", "q", "offset", "limit"]
    },
    "contact_book_add": {
        "description": "Interna: agrega un contacto desde la app.",
        "params": ["name", "phone", "relation"]
    },
    "contact_book_update": {
        "description": "Interna: cambia la relación o la marca de importante.",
        "params": ["id", "relation", "important"]
    },
    "contact_book_delete": {
        "description": "Interna: elimina un contacto.",
        "params": ["id"]
    }
}
