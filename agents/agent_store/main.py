import urllib.parse

from fastapi import FastAPI
from pydantic import BaseModel

from capabilities import CAPABILITIES

app = FastAPI(title="StoreAgent")


class ExecuteRequest(BaseModel):
    tool: str
    params: dict
    internal_user_id: str = ""


def _build_store_link(query: str, kind: str) -> dict:
    query = query.strip()
    if not query:
        return {"error": "No entendí qué quieres buscar en Play Store."}
    url = f"https://play.google.com/store/search?q={urllib.parse.quote(query)}"
    if kind.strip().lower() == "apps":
        url += "&c=apps"
    return {
        "result": f"Listo. Toca 'Abrir' para ver «{query}» en Google Play.",
        "action_url": url,
    }


@app.get("/")
def health_check():
    return {"status": "agent_store alive", "capabilities": list(CAPABILITIES.keys())}


@app.post("/execute")
def execute(req: ExecuteRequest):
    if req.tool == "store_search":
        p = req.params
        return _build_store_link(p.get("query", ""), p.get("kind", "apps"))
    return {"error": f"capability '{req.tool}' not declared"}