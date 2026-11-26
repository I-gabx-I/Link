import base64
import os
import httpx
from fastapi.responses import JSONResponse
from identity import resolve_app_user

ORCHESTRATOR_URL = os.getenv("ORCHESTRATOR_URL", "http://orchestrator:8001")


async def handle_app_message(install_id: str, message: str) -> dict:
    internal_user_id = resolve_app_user(install_id)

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


async def handle_app_document(install_id: str, question: str, filename: str, content: bytes) -> dict:
    internal_user_id = resolve_app_user(install_id)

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


async def handle_contacts_import(install_id: str, contacts: list[dict]) -> dict:
    internal_user_id = resolve_app_user(install_id)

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


async def handle_get_config(install_id: str):
    internal_user_id = resolve_app_user(install_id)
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


async def handle_put_config(install_id: str, profile, services):
    internal_user_id = resolve_app_user(install_id)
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


async def handle_document_match(install_id: str, query: str, names: list[str]) -> dict:
    internal_user_id = resolve_app_user(install_id)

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
