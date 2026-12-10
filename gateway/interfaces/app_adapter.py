import base64
import os
import httpx
from fastapi.responses import JSONResponse

ORCHESTRATOR_URL = os.getenv("ORCHESTRATOR_URL", "http://orchestrator:8001")


async def handle_app_message(internal_user_id: str, message: str) -> dict:
    try:
        async with httpx.AsyncClient(timeout=30.0) as client:
            response = await client.post(
                f"{ORCHESTRATOR_URL}/process",
                json={"message": message, "internal_user_id": internal_user_id},
            )
            response.raise_for_status()
            return response.json()
    except httpx.HTTPError:
        return {"type": "error", "reply": "No pude comunicarme con el asistente. Intentá de nuevo."}


async def handle_app_document(internal_user_id: str, question: str, filename: str, content: bytes) -> dict:
    try:
        # Más tiempo que un mensaje normal: hay que extraer el texto y consultar al LLM
        async with httpx.AsyncClient(timeout=90.0) as client:
            response = await client.post(
                f"{ORCHESTRATOR_URL}/document",
                json={
                    "internal_user_id": internal_user_id,
                    "question": question,
                    "filename": filename,
                    "file_b64": base64.b64encode(content).decode("ascii"),
                },
            )
            response.raise_for_status()
            return response.json()
    except httpx.HTTPError:
        return {"type": "error", "reply": "No pude comunicarme con el asistente para leer el documento. Intenta de nuevo."}


async def handle_contacts_import(internal_user_id: str, contacts: list[dict]) -> dict:
    try:
        async with httpx.AsyncClient(timeout=45.0) as client:
            response = await client.post(
                f"{ORCHESTRATOR_URL}/contacts/import",
                json={"internal_user_id": internal_user_id, "contacts": contacts},
            )
            response.raise_for_status()
            return response.json()
    except httpx.HTTPError:
        return {"type": "error", "reply": "No pude comunicarme con el asistente para importar los contactos. Intenta de nuevo."}


async def handle_get_config(internal_user_id: str):
    try:
        async with httpx.AsyncClient(timeout=20.0) as client:
            response = await client.get(f"{ORCHESTRATOR_URL}/config", params={"internal_user_id": internal_user_id})
            response.raise_for_status()
            return response.json()
    except httpx.HTTPError:
        return JSONResponse(
            status_code=503,
            content={"type": "error", "reply": "No pude comunicarme con el asistente para cargar la configuración."},
        )


async def handle_put_config(internal_user_id: str, profile, services):
    try:
        async with httpx.AsyncClient(timeout=20.0) as client:
            response = await client.put(
                f"{ORCHESTRATOR_URL}/config",
                json={"internal_user_id": internal_user_id, "profile": profile, "services": services},
            )
        # 422 = el servidor rechazó los datos: se reenvía tal cual, con los errores por campo
        if response.status_code in (200, 422):
            return JSONResponse(status_code=response.status_code, content=response.json())
        response.raise_for_status()
    except httpx.HTTPError:
        pass
    return JSONResponse(
        status_code=503,
        content={"type": "error", "reply": "No pude comunicarme con el asistente para guardar la configuración."},
    )


async def handle_document_match(internal_user_id: str, query: str, names: list[str]) -> dict:
    try:
        async with httpx.AsyncClient(timeout=45.0) as client:
            response = await client.post(
                f"{ORCHESTRATOR_URL}/document/match",
                json={"internal_user_id": internal_user_id, "query": query, "names": names},
            )
            response.raise_for_status()
            return response.json()
    except httpx.HTTPError:
        return {"type": "error", "reply": "No pude comunicarme con el asistente para buscar el documento. Intenta de nuevo."}


async def forward(method: str, path: str, **kwargs) -> JSONResponse:
    """Reenvía al Orchestrator conservando el código y el cuerpo de las respuestas esperadas."""
    try:
        async with httpx.AsyncClient(timeout=45.0) as client:
            response = await client.request(method, f"{ORCHESTRATOR_URL}{path}", **kwargs)
        if response.status_code in (200, 404, 422, 503):
            return JSONResponse(status_code=response.status_code, content=response.json())
    except (httpx.HTTPError, ValueError):
        pass
    return JSONResponse(status_code=503, content={"type": "error", "reply": "No pude comunicarme con el asistente. Intenta de nuevo."})
