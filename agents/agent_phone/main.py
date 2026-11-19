import re

from fastapi import FastAPI
from pydantic import BaseModel

from capabilities import CAPABILITIES

app = FastAPI(title="PhoneAgent")


class ExecuteRequest(BaseModel):
    tool: str
    params: dict
    internal_user_id: str = ""


def _build_call_link(contact: str, phone: str) -> dict:
    # El Orchestrator ya resolvió el teléfono con agent_contacts; este agente no toca Firestore.
    digits = re.sub(r"\D", "", phone or "")
    if not digits:
        return {"error": f"No tengo el teléfono de {contact}."}
    return {
        "result": f"Listo. Toca 'Abrir' para llamar a {contact}. Ahí tocas el botón verde para llamar.",
        "action_url": f"tel:+{digits}",
    }


@app.get("/")
def health_check():
    return {"status": "agent_phone alive", "capabilities": list(CAPABILITIES.keys())}


@app.post("/execute")
def execute(req: ExecuteRequest):
    if req.tool == "phone_call":
        p = req.params
        return _build_call_link(p.get("contact", ""), p.get("phone", ""))
    return {"error": f"capability '{req.tool}' not declared"}
