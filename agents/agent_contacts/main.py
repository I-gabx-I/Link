import hashlib
import os
import re
import unicodedata
from datetime import datetime, timezone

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
MAX_NAME = 60
MAX_RELATION = 30
MAX_PAGE = 200
PHONE_ERROR = "Ese número parece incompleto. Dime el número con todos sus dígitos."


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
            return {"error": PHONE_ERROR}
        data["phone"] = phone
    if p.get("telegram_username"):
        data["telegram_username"] = str(p["telegram_username"]).strip().lstrip("@")
    if len(data) == 1:
        return {"error": f"Dime el teléfono o el usuario de Telegram de {name} para guardarlo."}

    ref = _items(internal_user_id).document(_normalize_name(name))
    current = ref.get()
    # Lo agregado a mano es importante, salvo que la persona ya lo haya desmarcado
    if not current.exists or "important" not in current.to_dict():
        data.update(important=True, important_at=_now())
    # merge=True: si el contacto ya existe, solo se actualizan los campos que vienen
    ref.set(data, merge=True)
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
        existing = {d.id: d.to_dict() for d in _items(internal_user_id).stream()}
        batch = db.batch()
        for doc_id, data in valid.items():
            if "important" not in existing.get(doc_id, {}):
                data["important"] = False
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


def _now() -> str:
    return datetime.now(timezone.utc).isoformat()


# Id opaco: el del documento es el nombre y acabaría en los registros de las URL
def _public_id(doc_id: str) -> str:
    return hashlib.sha256(doc_id.encode("utf-8")).hexdigest()[:24]


def _all_contacts(internal_user_id: str) -> dict:
    """contact_book más los contactos que solo están en el mapa viejo, por id de documento."""
    book = {d.id: d.to_dict() for d in _items(internal_user_id).stream()}
    for norm, (old_name, username) in _legacy_contacts(internal_user_id).items():
        book.setdefault(norm, {"name": old_name.title()}).setdefault("telegram_username", username)
    return book


def _view(doc_id: str, data: dict) -> dict:
    channels = ["whatsapp", "llamadas"] if data.get("phone") else []
    if data.get("telegram_username"):
        channels.append("telegram")
    return {
        "id": _public_id(doc_id),
        "name": data.get("name", doc_id),
        "relation": data.get("relation", ""),
        "important": data.get("important") is True,
        "channels": channels,
    }


def _find(internal_user_id: str, public_id: str):
    for doc_id, data in _all_contacts(internal_user_id).items():
        if _public_id(doc_id) == public_id:
            return doc_id, data
    return None, None


def _book_list(internal_user_id: str, p: dict) -> dict:
    contacts = _all_contacts(internal_user_id)
    important = p.get("important")
    wanted = _normalize_name(p.get("q") or "")
    matches = [
        (doc_id, data) for doc_id, data in contacts.items()
        if (important is None or (data.get("important") is True) == important)
        and wanted in _normalize_name(data.get("name", doc_id))
    ]
    if important:
        # El primero que se marcó es el principal
        matches.sort(key=lambda m: (m[1].get("important_at") or "~", m[0]))
    else:
        matches.sort(key=lambda m: m[0])
    offset = max(0, int(p.get("offset") or 0))
    limit = min(MAX_PAGE, max(1, int(p.get("limit") or MAX_PAGE)))
    return {
        "contacts": [_view(*m) for m in matches[offset:offset + limit]],
        "total": len(matches),
        "total_all": len(contacts),
    }


def _validate_relation(value, errors: dict):
    relation = " ".join(str(value or "").split())
    if len(relation) > MAX_RELATION:
        errors["relation"] = f"La relación no puede pasar de {MAX_RELATION} caracteres."
    return relation


def _book_add(internal_user_id: str, p: dict) -> dict:
    errors: dict[str, str] = {}
    name = " ".join(str(p.get("name") or "").split())
    doc_id = _normalize_name(name)
    if not name:
        errors["name"] = "Escribe el nombre del contacto."
    elif len(name) > MAX_NAME:
        errors["name"] = f"El nombre no puede pasar de {MAX_NAME} caracteres."
    elif doc_id in (".", ".."):
        errors["name"] = "Ese nombre no es válido."
    phone = _normalize_phone(str(p.get("phone") or ""))
    if not phone:
        errors["phone"] = PHONE_ERROR
    relation = _validate_relation(p.get("relation"), errors)
    # No se sobrescribe en silencio el número de alguien que ya está guardado
    if "name" not in errors and doc_id in _all_contacts(internal_user_id):
        errors["name"] = "Ya tienes un contacto con ese nombre. Márcalo con ★ en «Ver todos»."
    if errors:
        return {"errors": errors}
    data = {"name": name, "phone": phone, "relation": relation, "important": True, "important_at": _now()}
    _items(internal_user_id).document(doc_id).set(data)
    return {"contact": _view(doc_id, data)}


def _book_update(internal_user_id: str, p: dict) -> dict:
    doc_id, data = _find(internal_user_id, p.get("id", ""))
    if doc_id is None:
        return {"not_found": True}
    errors: dict[str, str] = {}
    changes = {}
    if p.get("relation") is not None:
        changes["relation"] = _validate_relation(p["relation"], errors)
    if p.get("important") is not None:
        changes["important"] = bool(p["important"])
        if changes["important"] and data.get("important") is not True:
            changes["important_at"] = _now()
    if errors:
        return {"errors": errors}
    updated = {**data, **changes}
    _items(internal_user_id).document(doc_id).set(updated, merge=True)
    return {"contact": _view(doc_id, updated)}


def _book_delete(internal_user_id: str, p: dict) -> dict:
    doc_id, _data = _find(internal_user_id, p.get("id", ""))
    if doc_id is None:
        return {"not_found": True}
    _items(internal_user_id).document(doc_id).delete()
    # Si quedara en el mapa viejo, el asistente lo seguiría encontrando
    legacy_ref = db.collection("contacts").document(internal_user_id)
    legacy = legacy_ref.get()
    if legacy.exists:
        kept = {k: v for k, v in legacy.to_dict().items() if _normalize_name(k) != doc_id}
        legacy_ref.set(kept)
    return {"deleted": True}


BOOK_TOOLS = {
    "contact_book_list": _book_list,
    "contact_book_add": _book_add,
    "contact_book_update": _book_update,
    "contact_book_delete": _book_delete,
}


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
        if req.tool in BOOK_TOOLS:
            return BOOK_TOOLS[req.tool](req.internal_user_id, req.params)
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
