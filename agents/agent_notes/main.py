import os

import firebase_admin
from firebase_admin import credentials, firestore
from fastapi import FastAPI
from pydantic import BaseModel

from capabilities import CAPABILITIES

cred_path = os.getenv("FIREBASE_CREDENTIALS_PATH")
if not firebase_admin._apps:
    firebase_admin.initialize_app(credentials.Certificate(cred_path))
db = firestore.client()

app = FastAPI(title="NotesAgent")

MAX_NOTES_LISTED = 10


class ExecuteRequest(BaseModel):
    tool: str
    params: dict
    internal_user_id: str = ""


def _items(internal_user_id: str):
    return db.collection("notes").document(internal_user_id).collection("items")


def _add_note(internal_user_id: str, text: str) -> dict:
    text = text.strip()
    if not text:
        return {"error": "No entendí qué quieres anotar."}
    _items(internal_user_id).add({"text": text, "created_at": firestore.SERVER_TIMESTAMP})
    return {"result": f"Anotado: «{text}»."}


def _list_notes(internal_user_id: str) -> dict:
    docs = (
        _items(internal_user_id)
        .order_by("created_at", direction=firestore.Query.DESCENDING)
        .limit(MAX_NOTES_LISTED)
        .stream()
    )
    notes = [d.to_dict().get("text", "") for d in docs]
    if not notes:
        return {"result": "Todavía no tienes notas guardadas."}
    lines = "\n".join(f"- {n}" for n in notes)
    return {"result": f"Tus últimas notas:\n{lines}"}


@app.get("/")
def health_check():
    return {"status": "agent_notes alive", "capabilities": list(CAPABILITIES.keys())}


@app.post("/execute")
def execute(req: ExecuteRequest):
    try:
        if req.tool == "note_add":
            return _add_note(req.internal_user_id, req.params.get("text", ""))
        if req.tool == "note_list":
            return _list_notes(req.internal_user_id)
        return {"error": f"capability '{req.tool}' not declared"}
    except Exception as e:
        return {"error": f"No pude acceder a tus notas: {e}"}