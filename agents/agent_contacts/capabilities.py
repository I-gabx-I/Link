CAPABILITIES = {
    "contact_add": {
        "description": "Guarda o actualiza un contacto (nombre, teléfono y/o usuario de Telegram). P3.",
        "params": ["name", "phone", "telegram_username"]
    },
    "contact_list": {
        "description": "Lista los contactos guardados del usuario. P3.",
        "params": []
    },
    "contact_resolve": {
        "description": "Interna: la usa el Orchestrator para obtener el teléfono o usuario de Telegram de un contacto. No la elige el LLM. P3.",
        "params": ["name"]
    }
}
