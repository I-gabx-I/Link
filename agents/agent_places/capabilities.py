CAPABILITIES = {
    "place_add": {
        "description": "Guarda o actualiza un lugar con nombre (casa, hospital, trabajo) y su dirección. P3.",
        "params": ["name", "address"]
    },
    "place_list": {
        "description": "Lista los lugares guardados del usuario. P3.",
        "params": []
    },
    "place_resolve": {
        "description": "Interna: la usa el Orchestrator para cambiar un nombre guardado ('casa') por su dirección. No la elige el LLM. P3.",
        "params": ["name"]
    }
}
