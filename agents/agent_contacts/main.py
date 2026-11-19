import os
import re
import unicodedata

import firebase_admin
from firebase_admin import credentials, firestore
from fastapi import FastAPI
from pydantic import BaseModel

from capabilities import CAPABILITIES

cred_path = os.getenv("FIREBASE_CREDENTIALS_PATH")
if not firebase_admin._apps:
    firebase_admin.initialize_app(credentials.Certificate(cred_path))
db = firestore.client()

app = FastAPI(title="ContactsAgent")

COUNTRY_CODE_GT = "502"


class ExecuteRequest(BaseModel):
    tool: str
    params: dict
    internal_user_id: str = ""


def _normalize_name(name: str) -> str:
    """Minúsculas y sin tildes, para que 'María' y 'maria' sean el mismo contacto."""
    decomposed = unicodedata.normalize("NFD", name.strip().lower())
    plain = "".join(c for c in decomposed if unicodedata.category(c) != "Mn")
    return plain.replace("/", "-")  # '/' no es válido en un ID de Firestore


def _normalize_phone(raw: str):
    """Devuelve solo dígitos con código de país, o None si el número no es válido."""
    digits = re.sub(r"\D", "", raw or "")
    if len(digits) == 8:  # número local de Guatemala
        digits = COUNTRY_CODE_GT + digits
    return digits if len(digits) >= 8 else None


def _items(internal_user_id: str):
    return db.collection("contact_book").document(internal_user_id).collection("items")


def _legacy_telegram_username(internal_user_id: str, name: str):
    """Contactos viejos: contacts/{uid} era un mapa nombre -> usuario de Telegram."""
    doc = db.collection("contacts").document(internal_user_id).get()
    if not doc.exists:
        return None
    wanted = _normalize_name(name)
    for old_name, username in doc.to_dict().items():
        if _normalize_name(old_name) == wanted:
            return username
    return None


def _add_contact(internal_user_id: str, p: dict) -> dict:
    name = (p.get("name") or "").strip()
    if not name:
        return {"error": "No entendí el nombre del contacto."}

    data = {"name": name}
    if p.get("phone"):
        phone = _normalize_phone(str(p["phone"]))
        if not phone:
            return {"error": "Ese número parece incompleto. Dime el número con todos sus dígitos."}
        data["phone"] = phone
    if p.get("telegram_username"):
        data["telegram_username"] = str(p["telegram_username"]).strip().lstrip("@")
    if len(data) == 1:
        return {"error": f"Dime el teléfono o el usuario de Telegram de {name} para guardarlo."}

    # merge=True: si el contacto ya existe, solo se actualizan los campos que vienen
    _items(internal_user_id).document(_normalize_name(name)).set(data, merge=True)
    saved = []
    if "phone" in data:
        saved.append(f"teléfono {data['phone']}")
    if "telegram_username" in data:
        saved.append(f"Telegram @{data['telegram_username']}")
    return {"result": f"Guardé a {name} con {' y '.join(saved)}."}


def _list_contacts(internal_user_id: str) -> dict:
    names = {}
    for d in _items(internal_user_id).stream():
        names[d.id] = d.to_dict().get("name", d.id)
    legacy = db.collection("contacts").document(internal_user_id).get()
    if legacy.exists:
        for old_name in legacy.to_dict():
            names.setdefault(_normalize_name(old_name), old_name.title())
    if not names:
        return {"result": "Todavía no tienes contactos guardados."}
    return {"result": "Tus contactos: " + ", ".join(sorted(names.values())) + "."}


def _resolve_contact(internal_user_id: str, name: str) -> dict:
    """Busca primero en contact_book y completa con el mapa viejo si falta el usuario de Telegram."""
    doc = _items(internal_user_id).document(_normalize_name(name)).get()
    contact = doc.to_dict() if doc.exists else {}
    if not contact.get("telegram_username"):
        old_username = _legacy_telegram_username(internal_user_id, name)
        if old_username:
            contact["telegram_username"] = old_username
            contact.setdefault("name", name.strip())
    if not contact:
        return {"found": False}
    return {
        "found": True,
        "name": contact.get("name", name.strip()),
        "phone": contact.get("phone"),
        "telegram_username": contact.get("telegram_username"),
    }


@app.get("/")
def health_check():
    return {"status": "agent_contacts alive", "capabilities": list(CAPABILITIES.keys())}


@app.post("/execute")
def execute(req: ExecuteRequest):
    try:
        if req.tool == "contact_add":
            return _add_contact(req.internal_user_id, req.params)
        if req.tool == "contact_list":
            return _list_contacts(req.internal_user_id)
        if req.tool == "contact_resolve":
            return _resolve_contact(req.internal_user_id, req.params.get("name", ""))
        return {"error": f"capability '{req.tool}' not declared"}
    except Exception as e:
        return {"error": f"No pude acceder a tus contactos: {e}"}
