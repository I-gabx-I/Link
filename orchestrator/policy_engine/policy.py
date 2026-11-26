import os
import firebase_admin
from firebase_admin import credentials, firestore

cred_path = os.getenv("FIREBASE_CREDENTIALS_PATH")

if not firebase_admin._apps:
    cred = credentials.Certificate(cred_path)
    firebase_admin.initialize_app(cred)

db = firestore.client()

# Fase 3: tabla de riesgo. Se amplía cuando se agreguen agentes reales.
RISK_LEVELS = {
    "chat": 0,
    "echo": 1,
    "calendar_read": 0,
    "calendar_create": 3,
    "file_read": 0,
    "contact_add": 0,
    "contact_list": 0,
    "contact_import": 0,
    "telegram_send": 3,
    "whatsapp_send": 3,
    "phone_call": 3,
    "navigate_to": 1,
    "media_search": 1,
    "note_add": 0,
    "note_list": 0,
    "ride_request": 3,
    "store_search": 1,
    "document_query": 0,
    "flashlight": 0,
    "camera_open": 0,
    "weather_get": 0,
    "place_add": 0,
    "place_list": 0,
    "food_order": 3,
}

DEFAULT_GRANTED_TOOLS = list(RISK_LEVELS.keys())


def get_or_create_permissions(internal_user_id: str) -> dict:
    """Devuelve el documento de permisos: granted_tools y confirm_tools.

    Un usuario sin configuración queda con todo habilitado y sin confirmaciones extra.
    """
    doc_ref = db.collection("permissions").document(internal_user_id)
    doc = doc_ref.get()
    if doc.exists:
        data = doc.to_dict()
        return {
            "granted_tools": data.get("granted_tools", []),
            "confirm_tools": data.get("confirm_tools", []),
            "known_tools": data.get("known_tools"),
        }
    doc_ref.set({"granted_tools": DEFAULT_GRANTED_TOOLS})
    return {"granted_tools": DEFAULT_GRANTED_TOOLS, "confirm_tools": [], "known_tools": None}


def evaluate(tool: str, internal_user_id: str) -> dict:
    if tool not in RISK_LEVELS:
        return {"allowed": False, "reason": "herramienta_no_reconocida", "risk": None}

    permissions = get_or_create_permissions(internal_user_id)
    risk = RISK_LEVELS[tool]
    # El cuidador desactivó el servicio de esta herramienta
    if tool not in permissions["granted_tools"]:
        return {"allowed": False, "reason": "bloqueado_por_cuidador", "risk": risk}

    if risk >= 5:
        return {"allowed": False, "reason": "riesgo_bloqueado", "risk": risk}
    # Riesgo alto, o el cuidador exigió confirmación para esta herramienta
    if risk >= 3 or tool in permissions["confirm_tools"]:
        return {"allowed": "requiere_confirmacion", "reason": None, "risk": risk}

    return {"allowed": True, "reason": None, "risk": risk}
