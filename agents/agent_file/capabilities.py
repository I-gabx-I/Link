CAPABILITIES = {
    "file_read": {
        "description": "Busca y lee un archivo por nombre dentro de la carpeta restringida de documentos. Fase 4.",
        "params": ["query"]
    },
    "document_extract": {
        "description": "Extrae el texto de un PDF recibido en base64 (viene del teléfono). Interna: la usa el Orchestrator, no el LLM. P3.",
        "params": ["file_b64", "filename"]
    }
}
