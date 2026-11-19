import urllib.parse

from fastapi import FastAPI
from pydantic import BaseModel

from capabilities import CAPABILITIES

app = FastAPI(title="NavigationAgent")


class ExecuteRequest(BaseModel):
    tool: str
    params: dict
    internal_user_id: str = ""


# Waze solo documenta dos favoritos oficiales: casa y trabajo.
# Este agente solo los ve si el usuario NO guardó un lugar con ese nombre (el Orchestrator
# ya habría cambiado "casa" por la dirección guardada).
WAZE_FAVORITES = {"casa": "home", "home": "home", "trabajo": "work", "work": "work"}


def _waze_favorite(destination: str):
    name = destination.strip().lower()
    for article in ("mi ", "la ", "el "):
        if name.startswith(article):
            name = name[len(article):]
            break
    return WAZE_FAVORITES.get(name)


def _build_route(destination: str, app_name: str) -> dict:
    destination = destination.strip()
    if not destination:
        return {"error": "No entendí a dónde quieres ir."}
    encoded = urllib.parse.quote(destination)
    if app_name.strip().lower() == "waze":
        favorite = _waze_favorite(destination)
        if favorite:
            url = f"https://waze.com/ul?favorite={favorite}&navigate=yes"
        else:
            url = f"https://waze.com/ul?q={encoded}&navigate=yes"
        app_label = "Waze"
    else:
        url = f"https://www.google.com/maps/dir/?api=1&destination={encoded}"
        app_label = "Google Maps"
    return {
        "result": f"Listo. Toca 'Abrir' para ver la ruta a {destination} en {app_label}.",
        "action_url": url,
    }


@app.get("/")
def health_check():
    return {"status": "agent_navigation alive", "capabilities": list(CAPABILITIES.keys())}


@app.post("/execute")
def execute(req: ExecuteRequest):
    if req.tool == "navigate_to":
        p = req.params
        return _build_route(p.get("destination", ""), p.get("app", "maps"))
    return {"error": f"capability '{req.tool}' not declared"}