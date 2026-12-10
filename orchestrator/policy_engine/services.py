"""Catálogo único de servicios: agrupa las herramientas en cosas que entiende una persona.

El cuidador activa o desactiva SERVICIOS (no herramientas sueltas). La app dibuja su lista
a partir de este catálogo, así que agregar un servicio aquí lo hace aparecer sin tocar la app.

`chat` y `echo` no pertenecen a ningún servicio: no se muestran ni se pueden bloquear.
"""
from policy_engine.policy import RISK_LEVELS

# Herramientas que no se muestran ni se pueden bloquear
HIDDEN_TOOLS = {"chat", "echo"}

# `motivo`: por qué el servicio siempre pide confirmación (solo se usa si riesgo_max >= 3)
_SERVICES = [
    {
        "id": "mensajes", "nombre": "Mensajes",
        "descripcion": "Escribir por WhatsApp o Telegram a tus contactos.",
        "tools": ["whatsapp_send", "telegram_send"],
        "motivo": "porque envía mensajes en nombre de tu familiar",
        "motivo_personal": "porque envía mensajes en tu nombre",
    },
    {
        "id": "llamadas", "nombre": "Llamadas",
        "descripcion": "Llamar por teléfono a tus contactos.",
        "tools": ["phone_call"],
        "motivo": "porque llama a otras personas",
    },
    {
        "id": "calendario", "nombre": "Calendario",
        "descripcion": "Ver los próximos eventos y crear citas nuevas.",
        "tools": ["calendar_read", "calendar_create"],
        "motivo": "porque puede crear eventos en el calendario",
    },
    {
        "id": "transporte", "nombre": "Transporte (Uber)",
        "descripcion": "Preparar un viaje en Uber.",
        "tools": ["ride_request"],
        "motivo": "porque puede gastar dinero",
    },
    {
        "id": "mapas", "nombre": "Mapas y lugares",
        "descripcion": "Llegar a un lugar y guardar sitios como casa u hospital.",
        "tools": ["navigate_to", "place_add", "place_list"],
        "motivo": "",
    },
    {
        "id": "musica", "nombre": "Música y videos",
        "descripcion": "Buscar canciones, artistas y videos.",
        "tools": ["media_search"],
        "motivo": "",
    },
    {
        "id": "documentos", "nombre": "Documentos",
        "descripcion": "Leer y resumir los PDF del teléfono.",
        "tools": ["document_query", "file_read"],
        "motivo": "",
    },
    {
        "id": "comida", "nombre": "Comida",
        "descripcion": "Pedir comida a un restaurante por WhatsApp.",
        "tools": ["food_order"],
        "motivo": "porque puede gastar dinero",
    },
    {
        "id": "notas", "nombre": "Notas",
        "descripcion": "Anotar cosas y volver a leerlas.",
        "tools": ["note_add", "note_list"],
        "motivo": "",
    },
    {
        "id": "clima", "nombre": "Clima",
        "descripcion": "Saber si va a llover y qué temperatura hará.",
        "tools": ["weather_get"],
        "motivo": "",
    },
    {
        "id": "playstore", "nombre": "Play Store",
        "descripcion": "Buscar aplicaciones, juegos y libros.",
        "tools": ["store_search"],
        "motivo": "",
    },
    {
        "id": "linterna_camara", "nombre": "Linterna y cámara",
        "descripcion": "Prender la linterna y abrir la cámara.",
        "tools": ["flashlight", "camera_open"],
        "motivo": "",
    },
    {
        "id": "contactos", "nombre": "Contactos",
        "descripcion": "Guardar contactos y consultar la agenda.",
        "tools": ["contact_add", "contact_list", "contact_import"],
        "motivo": "",
    },
]


def _build_catalog() -> list[dict]:
    """Agrega `riesgo_max` (el mayor riesgo de sus herramientas) a cada servicio."""
    catalog = []
    for s in _SERVICES:
        riesgos = [RISK_LEVELS[t] for t in s["tools"] if t in RISK_LEVELS]
        catalog.append({**s, "riesgo_max": max(riesgos) if riesgos else 0})
    return catalog


SERVICES = _build_catalog()
SERVICES_BY_ID = {s["id"]: s for s in SERVICES}


def validate_catalog() -> None:
    """Verificación al arrancar: cada herramienta de RISK_LEVELS (salvo chat y echo) debe
    estar en exactamente un servicio, y todo lo que lista un servicio debe existir.
    Si falla, el Orchestrator no arranca: es preferible a tener una herramienta que el
    cuidador no puede controlar."""
    seen: dict[str, str] = {}
    ids = set()
    for s in SERVICES:
        if s["id"] in ids:
            raise RuntimeError(f"Servicio duplicado en el catálogo: {s['id']}")
        ids.add(s["id"])
        for tool in s["tools"]:
            if tool not in RISK_LEVELS:
                raise RuntimeError(f"El servicio '{s['id']}' lista '{tool}', que no está en RISK_LEVELS")
            if tool in HIDDEN_TOOLS:
                raise RuntimeError(f"'{tool}' no puede pertenecer a un servicio")
            if tool in seen:
                raise RuntimeError(f"'{tool}' está en dos servicios: '{seen[tool]}' y '{s['id']}'")
            seen[tool] = s["id"]
    missing = set(RISK_LEVELS) - HIDDEN_TOOLS - set(seen)
    if missing:
        raise RuntimeError(f"Herramientas sin servicio en el catálogo: {sorted(missing)}")


validate_catalog()
