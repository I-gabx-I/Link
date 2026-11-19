import re
import urllib.parse

from fastapi import FastAPI
from pydantic import BaseModel

from capabilities import CAPABILITIES

app = FastAPI(title="WhatsAppAgent")


class ExecuteRequest(BaseModel):
    tool: str
    params: dict
    internal_user_id: str = ""


def _build_link(contact: str, phone: str, message: str) -> dict:
    # El Orchestrator ya resolvió el teléfono con agent_contacts; este agente no toca Firestore.
    digits = re.sub(r"\D", "", phone or "")
    if not digits:
        return {"error": f"No tengo el teléfono de {contact}."}
    encoded = urllib.parse.quote(message)
    return {
        "result": f"Listo. Toca 'Abrir' para enviarle el mensaje a {contact} por WhatsApp. "
                  f"Ahí tocas 'Enviar'.",
        "action_url": f"https://wa.me/{digits}?text={encoded}",
    }


@app.get("/")
def health_check():
    return {"status": "agent_whatsapp alive", "capabilities": list(CAPABILITIES.keys())}


@app.post("/execute")
def execute(req: ExecuteRequest):
    if req.tool == "whatsapp_send":
        p = req.params
        return _build_link(p.get("contact", ""), p.get("phone", ""), p.get("message", ""))
    return {"error": f"capability '{req.tool}' not declared"}
