"""Actividad que ve el cuidador: solo una descripción corta, nunca mensajes, documentos ni teléfonos."""
import re
from datetime import datetime, timezone
from zoneinfo import ZoneInfo

from firebase_admin import firestore

from policy_engine.policy import db

LOCAL_ZONE = ZoneInfo("America/Guatemala")
MAX_EVENTS = 50
MAX_NAME = 40

# herramienta -> (descripción, descripción con el nombre del contacto)
DESCRIPTIONS = {
    "whatsapp_send": ("Preparó un mensaje de WhatsApp", "Preparó un mensaje de WhatsApp para {}"),
    "telegram_send": ("Preparó un mensaje de Telegram", "Preparó un mensaje de Telegram para {}"),
    "phone_call": ("Preparó una llamada", "Preparó una llamada a {}"),
    "food_order": ("Preparó un pedido", "Preparó un pedido a {}"),
    "weather_get": ("Consultó el clima", None),
    "calendar_read": ("Consultó el calendario", None),
    "calendar_create": ("Creó un evento en el calendario", None),
    "ride_request": ("Pidió un Uber", None),
    "navigate_to": ("Pidió una ruta", None),
    "media_search": ("Buscó música o videos", None),
    "store_search": ("Buscó en Google Play", None),
    "note_add": ("Guardó una nota", None),
    "note_list": ("Consultó sus notas", None),
    "place_add": ("Guardó un lugar", None),
    "place_list": ("Consultó sus lugares", None),
    "contact_add": ("Guardó un contacto", None),
    "contact_list": ("Consultó sus contactos", None),
    "document_query": ("Buscó un documento", None),
    "file_read": ("Buscó un archivo", None),
    "flashlight": ("Usó la linterna", None),
    "camera_open": ("Abrió la cámara", None),
    "assistant": ("Intentó usar Guardian en pausa", None),
}


def describe(tool: str, status: str, contact: str | None = None) -> str:
    plain, with_name = DESCRIPTIONS.get(tool, ("Usó el asistente", None))
    if tool == "assistant":
        return plain
    if status == "denied":
        # Sin contacto: lo bloqueado no se resolvió y el texto podría ser un número
        return f"{plain} (bloqueado)"
    name = re.sub(r"\+?\d[\d\s().-]{2,}\d", "", contact or "").strip()[:MAX_NAME]
    return with_name.format(name) if with_name and name else plain


def _items(internal_user_id: str):
    return db.collection("activity").document(internal_user_id).collection("items")


def record(internal_user_id: str, tool: str, status: str, contact: str | None = None):
    """status: done | confirmed | denied. Un fallo al registrar no afecta la respuesta."""
    try:
        _items(internal_user_id).add({
            "tool": tool,
            "status": status,
            "description": describe(tool, status, contact),
            "timestamp": datetime.now(timezone.utc),
        })
    except Exception as e:
        print(f"[WARN] No se pudo registrar la actividad: {type(e).__name__}")


def recent(internal_user_id: str, limit: int) -> dict:
    items = _items(internal_user_id)
    latest = items.order_by("timestamp", direction=firestore.Query.DESCENDING).limit(min(MAX_EVENTS, max(1, limit)))
    midnight = datetime.now(LOCAL_ZONE).replace(hour=0, minute=0, second=0, microsecond=0)
    today = [d.to_dict() for d in items.where("timestamp", ">=", midnight).stream()]
    return {
        "events": [
            {
                "tool": e["tool"],
                "status": e["status"],
                "description": e["description"],
                "timestamp": int(e["timestamp"].timestamp() * 1000),
            }
            for e in (d.to_dict() for d in latest.stream())
        ],
        "today": {
            "consultas": len(today),
            "bloqueadas": sum(e["status"] == "denied" for e in today),
        },
    }
