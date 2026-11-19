import urllib.parse

from fastapi import FastAPI
from pydantic import BaseModel

from capabilities import CAPABILITIES

app = FastAPI(title="RideAgent")


class ExecuteRequest(BaseModel):
    tool: str
    params: dict
    internal_user_id: str = ""


def _build_ride_link(destination: str) -> dict:
    destination = destination.strip()
    if not destination:
        return {"error": "No entendí a dónde quieres ir."}
    encoded = urllib.parse.quote(destination)
    url = (
        "https://m.uber.com/ul/?action=setPickup"
        "&pickup=my_location"
        f"&dropoff[nickname]={encoded}"
        f"&dropoff[formatted_address]={encoded}"
    )
    return {
        "result": f"Listo. Toca 'Abrir' para ver el viaje a {destination} en Uber. "
                  f"Ahí revisas el precio y confirmas.",
        "action_url": url,
    }


@app.get("/")
def health_check():
    return {"status": "agent_ride alive", "capabilities": list(CAPABILITIES.keys())}


@app.post("/execute")
def execute(req: ExecuteRequest):
    if req.tool == "ride_request":
        return _build_ride_link(req.params.get("destination", ""))
    return {"error": f"capability '{req.tool}' not declared"}