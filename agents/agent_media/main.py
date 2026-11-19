import urllib.parse

from fastapi import FastAPI
from pydantic import BaseModel

from capabilities import CAPABILITIES

app = FastAPI(title="MediaAgent")

SERVICES = {
    "youtube": ("YouTube", "https://www.youtube.com/results?search_query={q}"),
    "youtube_music": ("YouTube Music", "https://music.youtube.com/search?q={q}"),
    "spotify": ("Spotify", "https://open.spotify.com/search/{q}"),
}


class ExecuteRequest(BaseModel):
    tool: str
    params: dict
    internal_user_id: str = ""


def _build_media_link(query: str, service: str) -> dict:
    query = query.strip()
    if not query:
        return {"error": "No entendí qué quieres escuchar o ver."}
    key = service.strip().lower().replace(" ", "_")
    if key not in SERVICES:
        key = "youtube"
    label, template = SERVICES[key]
    url = template.format(q=urllib.parse.quote(query))
    return {
        "result": f"Listo. Toca 'Abrir' para buscar «{query}» en {label}.",
        "action_url": url,
    }


@app.get("/")
def health_check():
    return {"status": "agent_media alive", "capabilities": list(CAPABILITIES.keys())}


@app.post("/execute")
def execute(req: ExecuteRequest):
    if req.tool == "media_search":
        p = req.params
        return _build_media_link(p.get("query", ""), p.get("service", "youtube"))
    return {"error": f"capability '{req.tool}' not declared"}