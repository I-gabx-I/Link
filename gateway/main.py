from fastapi import Depends, FastAPI, Request, UploadFile, File, Form
from pydantic import BaseModel
from dotenv import load_dotenv
from auth import verify_token
from identity import resolve_firebase_user
from interfaces.telegram_adapter import handle_update
from interfaces.app_adapter import handle_app_message, handle_app_document, handle_contacts_import, handle_get_config, handle_put_config, handle_document_match

load_dotenv()

app = FastAPI(title="Gateway")


MAX_DOCUMENT_BYTES = 10 * 1024 * 1024  # 10 MB
MAX_IMPORT_CONTACTS = 200  # contactos por llamada de importación


class AppMessage(BaseModel):
    install_id: str | None = None
    message: str


class ConfigIn(BaseModel):
    install_id: str | None = None
    profile: dict | None = None
    services: list | None = None


MAX_MATCH_NAMES = 50  # nombres de PDF por consulta de /app/document/match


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


@app.get("/")
def health_check():
    return {"status": "gateway alive"}


@app.post("/webhook/telegram")
async def telegram_webhook(request: Request):
    data = await request.json()
    await handle_update(data)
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
