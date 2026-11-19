import urllib.parse

from fastapi import FastAPI
from pydantic import BaseModel

from capabilities import CAPABILITIES

app = FastAPI(title="TelegramAgent")


class ExecuteRequest(BaseModel):
    tool: str
    params: dict
    internal_user_id: str = ""


def _build_send_link(contact: str, username: str, message: str) -> dict:
    # El Orchestrator ya resolvió el usuario con agent_contacts; este agente no toca Firestore.
    username = (username or "").strip().lstrip("@")
    if not username:
        return {"error": f"No tengo el usuario de Telegram de {contact}."}
    encoded = urllib.parse.quote(message)
    return {
        "result": f"Listo. Toca 'Abrir' para enviarle el mensaje a {contact} desde Telegram.",
        "action_url": f"https://t.me/{username}?text={encoded}",
    }


@app.get("/")
def health_check():
    return {"status": "agent_telegram alive", "capabilities": list(CAPABILITIES.keys())}


@app.post("/execute")
def execute(req: ExecuteRequest):
    if req.tool == "telegram_send":
        p = req.params
        return _build_send_link(p.get("contact", ""), p.get("telegram_username", ""), p.get("message", ""))
    return {"error": f"capability '{req.tool}' not declared"}
