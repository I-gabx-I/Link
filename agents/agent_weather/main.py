import httpx
from fastapi import FastAPI
from pydantic import BaseModel

from capabilities import CAPABILITIES

app = FastAPI(title="WeatherAgent")

# Open-Meteo: API gratuita y sin llave (uso no comercial). Docs: https://open-meteo.com/en/docs
GEOCODING_URL = "https://geocoding-api.open-meteo.com/v1/search"
FORECAST_URL = "https://api.open-meteo.com/v1/forecast"
TIMEOUT_SECONDS = 8.0

# Sin lugar se usa Ciudad de Guatemala, así no hace falta geocodificar
DEFAULT_PLACE = {"name": "Ciudad de Guatemala", "latitude": 14.6407, "longitude": -90.5133}
TIMEZONE = "America/Guatemala"


class ExecuteRequest(BaseModel):
    tool: str
    params: dict
    internal_user_id: str = ""


def _find_place(client: httpx.Client, name: str):
    """Busca el lugar, primero en Guatemala (así 'Antigua' no cae en Antigua y Barbuda)."""
    for country in ("GT", None):
        query = {"name": name, "count": 1, "language": "es"}
        if country:
            query["countryCode"] = country
        results = client.get(GEOCODING_URL, params=query).json().get("results")
        if results:
            return results[0]
    return None


def _describe_day(label: str, place_name: str, daily: dict, i: int) -> str:
    low = round(daily["temperature_2m_min"][i])
    high = round(daily["temperature_2m_max"][i])
    rain = daily["precipitation_probability_max"][i]
    where = f" en {place_name}" if label == "Hoy" else ""
    rain_text = f", {round(rain)} % de probabilidad de lluvia" if rain is not None else ""
    return f"{label}{where}: entre {low} °C y {high} °C{rain_text}."


def _get_weather(place: str) -> dict:
    try:
        with httpx.Client(timeout=TIMEOUT_SECONDS) as client:
            if place.strip():
                found = _find_place(client, place.strip())
                if not found:
                    return {"error": f"No encontré un lugar llamado '{place}'. Prueba con otro nombre."}
                spot = {"name": found["name"], "latitude": found["latitude"], "longitude": found["longitude"]}
            else:
                spot = DEFAULT_PLACE
            data = client.get(FORECAST_URL, params={
                "latitude": spot["latitude"],
                "longitude": spot["longitude"],
                "daily": "temperature_2m_max,temperature_2m_min,precipitation_probability_max",
                "timezone": TIMEZONE,
                "forecast_days": 2,
            }).json()
        daily = data["daily"]
        today = _describe_day("Hoy", spot["name"], daily, 0)
        tomorrow = _describe_day("Mañana", spot["name"], daily, 1)
        return {"result": f"{today} {tomorrow}"}
    except (httpx.HTTPError, KeyError, ValueError, IndexError):
        return {"error": "No pude consultar el clima en este momento. Intenta de nuevo en unos minutos."}


@app.get("/")
def health_check():
    return {"status": "agent_weather alive", "capabilities": list(CAPABILITIES.keys())}


@app.post("/execute")
def execute(req: ExecuteRequest):
    if req.tool == "weather_get":
        return _get_weather(str(req.params.get("place") or ""))
    return {"error": f"capability '{req.tool}' not declared"}
