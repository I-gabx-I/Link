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
MAX_IMPORT = 500  # tope de un batch de Firestore; el Gateway ya limita a 200 por llamada
MAX_LISTED = 30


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


def _legacy_contacts(internal_user_id: str) -> dict:
    """Contactos viejos: contacts/{uid} era un mapa nombre -> usuario de Telegram.
    Se devuelve como {nombre_normalizado: (nombre, usuario)}."""
    doc = db.collection("contacts").document(internal_user_id).get()
    if not doc.exists:
        return {}
    return {_normalize_name(old): (old, username) for old, username in doc.to_dict().items()}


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


def _import_contacts(internal_user_id: str, contacts) -> dict:
    """Importa la agenda del teléfono en un solo batch. Volver a importar actualiza, no duplica."""
    if not isinstance(contacts, list):
        return {"error": "La lista de contactos no es válida."}
    if len(contacts) > MAX_IMPORT:
        return {"error": f"Son demasiados contactos de una vez (máximo {MAX_IMPORT})."}

    valid = {}  # nombre_normalizado -> datos; si el mismo nombre viene dos veces, gana el último
    skipped = 0
    for c in contacts:
        name = str(c.get("name") or "").strip() if isinstance(c, dict) else ""
        phone = _normalize_phone(str(c.get("phone") or "")) if isinstance(c, dict) else None
        doc_id = _normalize_name(name)
        if not doc_id or not phone:
            skipped += 1
            continue
        valid[doc_id] = {"name": name, "phone": phone}

    if valid:
        batch = db.batch()
        for doc_id, data in valid.items():
            # merge=True actualiza nombre y teléfono sin borrar, por ejemplo, el usuario de Telegram
            batch.set(_items(internal_user_id).document(doc_id), data, merge=True)
        batch.commit()
    return {
        "result": f"Importé {len(valid)} contactos; {skipped} no tenían un número válido.",
        "imported": len(valid),
        "skipped": skipped,
    }


def _list_contacts(internal_user_id: str) -> dict:
    names = {}
    for d in _items(internal_user_id).stream():
        names[d.id] = d.to_dict().get("name", d.id)
    for norm, (old_name, _username) in _legacy_contacts(internal_user_id).items():
        names.setdefault(norm, old_name.title())
    if not names:
        return {"result": "Todavía no tienes contactos guardados."}
    ordered = sorted(names.values())
    shown = ", ".join(ordered[:MAX_LISTED])
    more = f" y {len(ordered) - MAX_LISTED} más" if len(ordered) > MAX_LISTED else ""
    return {"result": f"Tus contactos: {shown}{more}."}


def _contact_reply(display_name: str, book_data: dict, legacy_username):
    """Une el contacto de contact_book con el usuario de Telegram del mapa viejo, si falta."""
    contact = dict(book_data or {})
    if not contact.get("telegram_username") and legacy_username:
        contact["telegram_username"] = legacy_username
    if not contact:
        return {"found": False}
    return {
        "found": True,
        "name": contact.get("name", display_name),
        "phone": contact.get("phone"),
        "telegram_username": contact.get("telegram_username"),
    }


def _resolve_contact(internal_user_id: str, name: str) -> dict:
    """Resuelve un contacto por nombre.

    1) Coincidencia exacta del nombre completo.
    2) Si no hay, contactos cuyo nombre CONTENGA lo pedido. Con una sola coincidencia se usa;
       con varias NO se elige: se devuelve la lista (`ambiguous`) para que el Orchestrator pregunte.
    """
    wanted = _normalize_name(name)
    if not wanted:
        return {"found": False}
    legacy = _legacy_contacts(internal_user_id)

    doc = _items(internal_user_id).document(wanted).get()
    if doc.exists or wanted in legacy:
        legacy_username = legacy.get(wanted, (None, None))[1]
        return _contact_reply(name.strip(), doc.to_dict() if doc.exists else {}, legacy_username)

    # Sin coincidencia exacta: buscar por "contiene" en la agenda y en el mapa viejo
    book = {d.id: d.to_dict() for d in _items(internal_user_id).stream()}
    matches = {}  # nombre_normalizado -> nombre para mostrar
    for doc_id, data in book.items():
        if wanted in _normalize_name(data.get("name", doc_id)):
            matches[doc_id] = data.get("name", doc_id)
    for norm, (old_name, _username) in legacy.items():
        if wanted in norm and norm not in matches:
            matches[norm] = old_name.title()

    if not matches:
        return {"found": False}
    if len(matches) > 1:
        return {"found": False, "ambiguous": sorted(matches.values())}
    only_id, only_name = next(iter(matches.items()))
    return _contact_reply(only_name, book.get(only_id, {}), legacy.get(only_id, (None, None))[1])


@app.get("/")
def health_check():
    return {"status": "agent_contacts alive", "capabilities": list(CAPABILITIES.keys())}


@app.post("/execute")
def execute(req: ExecuteRequest):
    try:
        if req.tool == "contact_add":
            return _add_contact(req.internal_user_id, req.params)
        if req.tool == "contact_import":
            return _import_contacts(req.internal_user_id, req.params.get("contacts"))
        if req.tool == "contact_list":
            return _list_contacts(req.internal_user_id)
        if req.tool == "contact_resolve":
            return _resolve_contact(req.internal_user_id, req.params.get("name", ""))
        return {"error": f"capability '{req.tool}' not declared"}
    except Exception as e:
        return {"error": f"No pude acceder a tus contactos: {e}"}
