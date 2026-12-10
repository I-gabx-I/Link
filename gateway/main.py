import logging

from fastapi import Depends, FastAPI, HTTPException, Path, Request, UploadFile, File, Form
from pydantic import BaseModel
from dotenv import load_dotenv
from auth import verify_token
from identity import resolve_firebase_user
from interfaces.telegram_adapter import handle_update
from interfaces.app_adapter import handle_app_message, handle_app_document, handle_contacts_import, handle_get_config, handle_put_config, handle_document_match, forward

load_dotenv()

app = FastAPI(title="Gateway")


# Los parámetros de búsqueda pueden llevar nombres de contactos: no van al registro de accesos
class _HideQueryString(logging.Filter):
    def filter(self, record: logging.LogRecord) -> bool:
        if isinstance(record.args, tuple) and len(record.args) == 5:
            client, method, path, version, status = record.args
            record.args = (client, method, str(path).split("?")[0], version, status)
        return True


logging.getLogger("uvicorn.access").addFilter(_HideQueryString())


MAX_DOCUMENT_BYTES = 10 * 1024 * 1024
MAX_IMPORT_CONTACTS = 200


class AppMessage(BaseModel):
    install_id: str | None = None
    message: str


class ConfigIn(BaseModel):
    install_id: str | None = None
    profile: dict | None = None
    services: list | None = None


MAX_MATCH_NAMES = 50


class DocumentMatchIn(BaseModel):
    install_id: str | None = None
    query: str
    names: list[str]


class ContactIn(BaseModel):
    name: str
    phone: str


class ContactsImport(BaseModel):
    install_id: str | None = None
    contacts: list[ContactIn]


class NewContact(BaseModel):
    install_id: str | None = None
    name: str = ""
    phone: str = ""
    relation: str = ""


class ContactPatch(BaseModel):
    install_id: str | None = None
    relation: str | None = None
    important: bool | None = None


CONTACT_ID = Path(pattern="^[0-9a-f]{24}$")


@app.get("/")
def health_check():
    return {"status": "gateway alive"}


@app.post("/webhook/telegram")
async def telegram_webhook(request: Request):
    data = await request.json()
    if not await handle_update(data):
        raise HTTPException(status_code=503, detail="Telegram is not configured")
    return {"ok": True}


def _user_id(claims: dict, install_id: str | None) -> str:
    return resolve_firebase_user(claims["uid"], install_id, claims.get("email"))


@app.post("/app/message")
async def app_message(body: AppMessage, claims: dict = Depends(verify_token)):
    return await handle_app_message(_user_id(claims, body.install_id), body.message)


@app.post("/app/document")
async def app_document(
    install_id: str | None = Form(None),
    question: str = Form(...),
    file: UploadFile = File(...),
    claims: dict = Depends(verify_token),
):
    content = await file.read(MAX_DOCUMENT_BYTES + 1)  # leer uno de más basta para saber si se pasó
    if len(content) > MAX_DOCUMENT_BYTES:
        return {"type": "error", "reply": "Ese PDF es muy grande; puedo leer documentos de hasta 10 MB."}
    return await handle_app_document(_user_id(claims, install_id), question, file.filename or "documento.pdf", content)


@app.post("/app/contacts/import")
async def app_contacts_import(body: ContactsImport, claims: dict = Depends(verify_token)):
    if len(body.contacts) > MAX_IMPORT_CONTACTS:
        return {"type": "error", "reply": f"Envía los contactos en grupos de máximo {MAX_IMPORT_CONTACTS}."}
    return await handle_contacts_import(_user_id(claims, body.install_id), [c.model_dump() for c in body.contacts])


@app.get("/app/config")
async def app_get_config(install_id: str | None = None, claims: dict = Depends(verify_token)):
    return await handle_get_config(_user_id(claims, install_id))


@app.put("/app/config")
async def app_put_config(body: ConfigIn, claims: dict = Depends(verify_token)):
    # El Gateway solo autentica y reenvía; las reglas de la configuración viven en el Orchestrator
    return await handle_put_config(_user_id(claims, body.install_id), body.profile, body.services)


@app.post("/app/document/match")
async def app_document_match(body: DocumentMatchIn, claims: dict = Depends(verify_token)):
    """Recibe solo NOMBRES de archivo (nunca contenido) para que el asistente elija cuál buscó la persona."""
    if len(body.names) > MAX_MATCH_NAMES:
        return {"type": "error", "reply": f"Envía como máximo {MAX_MATCH_NAMES} nombres."}
    return await handle_document_match(_user_id(claims, body.install_id), body.query, body.names)


@app.get("/app/contacts")
async def app_contacts_list(
    important: bool | None = None,
    q: str = "",
    offset: int = 0,
    limit: int = 200,
    install_id: str | None = None,
    claims: dict = Depends(verify_token),
):
    body = {"internal_user_id": _user_id(claims, install_id), "important": important, "q": q[:60], "offset": offset, "limit": limit}
    return await forward("POST", "/contacts/search", json=body)


@app.post("/app/contacts")
async def app_contacts_add(body: NewContact, claims: dict = Depends(verify_token)):
    data = {"internal_user_id": _user_id(claims, body.install_id), "name": body.name, "phone": body.phone, "relation": body.relation}
    return await forward("POST", "/contacts", json=data)


@app.patch("/app/contacts/{contact_id}")
async def app_contacts_update(body: ContactPatch, contact_id: str = CONTACT_ID, claims: dict = Depends(verify_token)):
    data = {"internal_user_id": _user_id(claims, body.install_id), "relation": body.relation, "important": body.important}
    return await forward("PATCH", f"/contacts/{contact_id}", json=data)


@app.delete("/app/contacts/{contact_id}")
async def app_contacts_delete(contact_id: str = CONTACT_ID, install_id: str | None = None, claims: dict = Depends(verify_token)):
    return await forward("DELETE", f"/contacts/{contact_id}", params={"internal_user_id": _user_id(claims, install_id)})


@app.get("/app/activity")
async def app_activity(limit: int = 10, install_id: str | None = None, claims: dict = Depends(verify_token)):
    return await forward("GET", "/activity", params={"internal_user_id": _user_id(claims, install_id), "limit": limit})
