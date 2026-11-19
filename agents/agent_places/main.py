import os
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

app = FastAPI(title="PlacesAgent")

LEADING_ARTICLES = ("mi ", "la ", "el ")


class ExecuteRequest(BaseModel):
    tool: str
    params: dict
    internal_user_id: str = ""


def _normalize_name(name: str) -> str:
    """Minúsculas, sin tildes y sin 'mi/la/el' al inicio: 'Mi Casa' y 'casa' son el mismo lugar."""
    decomposed = unicodedata.normalize("NFD", name.strip().lower())
    plain = "".join(c for c in decomposed if unicodedata.category(c) != "Mn")
    for article in LEADING_ARTICLES:
        if plain.startswith(article):
            plain = plain[len(article):]
            break
    return plain.replace("/", "-")  # '/' no es válido en un ID de Firestore


def _items(internal_user_id: str):
    return db.collection("places").document(internal_user_id).collection("items")


def _add_place(internal_user_id: str, name: str, address: str) -> dict:
    name, address = name.strip(), address.strip()
    if not name or not address:
        return {"error": "Dime el nombre del lugar y su dirección, por ejemplo: 'guarda mi casa: 5a avenida 10-20 zona 1'."}
    _items(internal_user_id).document(_normalize_name(name)).set({"name": name, "address": address})
    return {"result": f"Guardé «{name}»: {address}."}


def _list_places(internal_user_id: str) -> dict:
    places = [d.to_dict() for d in _items(internal_user_id).stream()]
    if not places:
        return {"result": "Todavía no tienes lugares guardados."}
    lines = "\n".join(f"- {p.get('name')}: {p.get('address')}" for p in places)
    return {"result": f"Tus lugares guardados:\n{lines}"}


def _resolve_place(internal_user_id: str, name: str) -> dict:
    doc = _items(internal_user_id).document(_normalize_name(name)).get()
    if not doc.exists:
        return {"found": False}
    return {"found": True, "name": doc.to_dict().get("name", name), "address": doc.to_dict().get("address")}


@app.get("/")
def health_check():
    return {"status": "agent_places alive", "capabilities": list(CAPABILITIES.keys())}


@app.post("/execute")
def execute(req: ExecuteRequest):
    try:
        if req.tool == "place_add":
            return _add_place(req.internal_user_id, req.params.get("name", ""), req.params.get("address", ""))
        if req.tool == "place_list":
            return _list_places(req.internal_user_id)
        if req.tool == "place_resolve":
            return _resolve_place(req.internal_user_id, req.params.get("name", ""))
        return {"error": f"capability '{req.tool}' not declared"}
    except Exception as e:
        return {"error": f"No pude acceder a tus lugares guardados: {e}"}
