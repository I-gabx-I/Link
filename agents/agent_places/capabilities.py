CAPABILITIES = {
    "place_add": {
        "description": "Guarda o actualiza un lugar con nombre (casa, hospital, trabajo) y su dirección.",
        "params": ["name", "address"]
    },
    "place_list": {
        "description": "Lista los lugares guardados del usuario.",
        "params": []
    },
    "place_resolve": {
        "description": "Interna: la usa el Orchestrator para cambiar un nombre guardado ('casa') por su dirección. No la elige el LLM.",
        "params": ["name"]
    }
}
