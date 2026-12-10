import asyncio
import traceback

from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse
from pydantic import BaseModel
import httpx

from llm_planner.planner import plan_action, answer_from_document, match_document_name, NO_MATCH
from llm_planner.tools_registry import AVAILABLE_TOOLS
from policy_engine.policy import evaluate as policy_evaluate
from policy_engine import pending_actions as pending
from policy_engine import config as caregiver_config
import activity_log

app = FastAPI(title="Orchestrator")

AGENT_URLS = {
    "echo": "http://agent_echo:8003",
    "calendar_read": "http://agent_calendar:8004",
    "calendar_create": "http://agent_calendar:8004",
    "file_read": "http://agent_file:8005",
    "contact_add": "http://agent_contacts:8012",
    "contact_list": "http://agent_contacts:8012",
    "contact_resolve": "http://agent_contacts:8012",
    "contact_import": "http://agent_contacts:8012",
    "telegram_send": "http://agent_telegram:8006",
    "whatsapp_send": "http://agent_whatsapp:8013",
    "phone_call": "http://agent_phone:8014",
    "navigate_to": "http://agent_navigation:8007",
    "media_search": "http://agent_media:8008",
    "note_add": "http://agent_notes:8009",
    "note_list": "http://agent_notes:8009",
    "ride_request": "http://agent_ride:8010",
    "store_search": "http://agent_store:8011",
    "document_extract": "http://agent_file:8005",
    "weather_get": "http://agent_weather:8015",
    "place_add": "http://agent_places:8016",
    "place_list": "http://agent_places:8016",
    "place_resolve": "http://agent_places:8016",


}




# Herramientas que necesitan el dato de un contacto:
# herramienta -> (param con el nombre, campo que se resuelve, nombre del dato, cómo pedirlo)
SAVE_PHONE_HINT = "guarda a {name}, su número es 5555 1234"
CONTACT_TOOLS = {
    "whatsapp_send": ("contact", "phone", "teléfono", SAVE_PHONE_HINT),
    "phone_call": ("contact", "phone", "teléfono", SAVE_PHONE_HINT),
    "telegram_send": ("contact", "telegram_username", "usuario de Telegram", "guarda a {name}, su usuario de Telegram es su_usuario"),
    # El restaurante se guarda como un contacto con su teléfono; el pedido sale por WhatsApp
    "food_order": ("restaurant", "phone", "teléfono", SAVE_PHONE_HINT),
}


# Herramientas con un destino que puede ser un lugar guardado ("casa", "hospital")
PLACE_TOOLS = {"navigate_to", "ride_request"}

# Herramientas que ejecuta el teléfono, no un agente: el Orchestrator solo le dice a la app qué hacer.
# tool -> mensaje inicial que ve el usuario mientras la app trabaja
DEVICE_TOOLS = {
    "document_query": "Buscando el documento…",
    "flashlight": "Un momento…",
    "camera_open": "Abriendo la cámara…",
}


BLOCKED_REPLY = "Tu cuidador desactivó este servicio. Si lo necesitas, pídele que lo active."
PERSONAL_BLOCKED_REPLY = "Desactivaste este servicio en Ajustes. Podés activarlo ahí cuando quieras."
PAUSED_REPLY = "Guardian está en pausa. Tu cuidador puede reactivarlo."
PERSONAL_PAUSED_REPLY = "Guardian está en pausa. Podés reactivarlo en Ajustes."
SATURATED_REPLY = "El asistente está saturado en este momento, intenta de nuevo en unos segundos."
NOT_UNDERSTOOD_REPLY = "No te entendí bien. ¿Me lo puedes decir de otra forma, una cosa a la vez?"
EXTRA_ACTIONS_NOTE = "Hice lo primero que pediste; para lo demás, pídemelo de nuevo."
# Si lo primero todavía espera confirmación, no se puede decir que ya se hizo
EXTRA_ACTIONS_NOTE_PENDING = "Primero confirma esto; para lo demás, pídemelo de nuevo."


class IncomingMessage(BaseModel):
    message: str
    internal_user_id: str


MAX_IMPORT_CONTACTS = 200


class ImportedContact(BaseModel):
    name: str
    phone: str


class ContactsImportRequest(BaseModel):
    internal_user_id: str
    contacts: list[ImportedContact]


class ContactsQuery(BaseModel):
    internal_user_id: str
    important: bool | None = None
    q: str = ""
    offset: int = 0
    limit: int = 200


class ContactCreate(BaseModel):
    internal_user_id: str
    name: str = ""
    phone: str = ""
    relation: str = ""


class ContactUpdate(BaseModel):
    internal_user_id: str
    relation: str | None = None
    important: bool | None = None


class ConfigUpdate(BaseModel):
    internal_user_id: str
    profile: dict | None = None
    services: list | None = None


MAX_MATCH_NAMES = 50


class DocumentMatchRequest(BaseModel):
    internal_user_id: str
    query: str
    names: list[str]


class DocumentRequest(BaseModel):
    internal_user_id: str
    question: str
    filename: str
    file_b64: str


def _blocked_reply(internal_user_id: str) -> str:
    if caregiver_config.get_usage_mode(internal_user_id) == "personal":
        return PERSONAL_BLOCKED_REPLY
    return BLOCKED_REPLY


def _paused_response(internal_user_id: str) -> dict | None:
    paused, usage_mode = caregiver_config.get_assistant_state(internal_user_id)
    if not paused:
        return None
    return {"type": "denied", "reply": PERSONAL_PAUSED_REPLY if usage_mode == "personal" else PAUSED_REPLY}


def _log_activity(internal_user_id: str, tool: str, status: str, params: dict | None = None):
    name_param = CONTACT_TOOLS[tool][0] if tool in CONTACT_TOOLS else None
    contact = str((params or {}).get(name_param, "")) if name_param else None
    activity_log.record(internal_user_id, tool, status, contact)


def _logged(reply: dict, internal_user_id: str, tool: str, status: str, params: dict) -> dict:
    # Solo cuenta lo que se llegó a hacer: ni errores ni preguntas de aclaración
    if reply["type"] in ("result", "device_action"):
        _log_activity(internal_user_id, tool, status, params)
    return reply


@app.exception_handler(Exception)
async def unexpected_error(request: Request, exc: Exception):
    """Red de seguridad: un fallo inesperado llega a la app como un `error` entendible, no como un 500."""
    traceback.print_exception(exc)
    return JSONResponse({"type": "error", "reply": "Algo salió mal de mi lado. Intenta de nuevo en unos segundos."})


@app.get("/")
def health_check():
    return {"status": "orchestrator alive"}


def _summarize_action(tool: str, params: dict) -> str:
    if tool == "calendar_create":
        return f"Crear el evento '{params.get('summary')}' el {params.get('date')} a las {params.get('time')}."
    if tool == "telegram_send":
        return f"Enviarle un mensaje a {params.get('contact')}: \"{params.get('message')}\"."
    if tool == "ride_request":
        return f"Preparar un viaje en Uber hacia {params.get('destination')}. El precio y el pago se confirman en Uber."
    if tool == "whatsapp_send":
        return f"Enviarle por WhatsApp a {params.get('contact')}: \"{params.get('message')}\"."
    if tool == "phone_call":
        return f"Llamar a {params.get('contact')}."
    if tool == "food_order":
        return f"Pedir por WhatsApp a {params.get('restaurant')}: {params.get('order')}."
    if tool == "media_search":
        return f"Buscar música o videos: {params.get('query')}."
    if tool == "navigate_to":
        return f"Abrir la ruta hacia {params.get('destination')}."
    if tool == "store_search":
        return f"Buscar en Google Play: {params.get('query')}."
    if tool == "note_add":
        return f"Guardar la nota: \"{params.get('text')}\"."
    if tool == "note_list":
        return "Leer tus notas."
    if tool == "calendar_read":
        return "Ver tus próximos eventos del calendario."
    if tool == "weather_get":
        return f"Consultar el clima{' en ' + params['place'] if params.get('place') else ''}."
    if tool == "document_query":
        return f"Buscar el documento '{params.get('query')}' en el teléfono y leerlo."
    if tool == "flashlight":
        return "Prender la linterna." if params.get("state") == "on" else "Apagar la linterna."
    if tool == "camera_open":
        return "Abrir la cámara."
    if tool == "place_add":
        return f"Guardar el lugar {params.get('name')}: {params.get('address')}."
    if tool == "place_list":
        return "Leer tus lugares guardados."
    if tool == "contact_add":
        return f"Guardar el contacto {params.get('name')}."
    if tool == "contact_list":
        return "Leer tu lista de contactos."
    if tool == "file_read":
        return f"Buscar el archivo '{params.get('query')}'."
    return "Hacer lo que pediste."

def _device_action(tool: str, params: dict) -> dict:
    return {"type": "device_action", "reply": DEVICE_TOOLS[tool], "action": tool, "params": params}


async def _execute_tool(tool: str, params: dict, internal_user_id: str) -> dict:
    if tool == "food_order":
        # Un pedido es un mensaje de WhatsApp al restaurante: se reutiliza agent_whatsapp
        tool = "whatsapp_send"
        params = {"contact": params["restaurant"], "phone": params["phone"], "message": params["message"]}
    if tool not in AGENT_URLS:
        return {"type": "info", "reply": "No encontré una acción para hacer eso todavía."}
    agent_url = AGENT_URLS[tool]
    try:
        async with httpx.AsyncClient(timeout=15.0) as client:
            agent_response = await client.post(
                f"{agent_url}/execute",
                json={"tool": tool, "params": params, "internal_user_id": internal_user_id},
            )
        result = agent_response.json()
    except (httpx.HTTPError, ValueError):
        return {
            "type": "error",
            "reply": "Ese servicio no está disponible en este momento. Los demás siguen funcionando.",
        }
    if "error" in result:
        return {"type": "error", "reply": f"Hubo un problema ejecutando la acción: {result['error']}"}
    return {
        "type": "result",
        "reply": result.get("result", "Sin respuesta del agente"),
        "action_url": result.get("action_url"),
    }


async def _resolve_contact_params(tool: str, params: dict, internal_user_id: str):
    """Pide a agent_contacts el dato del contacto que necesita el canal.

    Devuelve (params_completos, None) si todo salió bien, o (None, respuesta) si hay que
    contestarle al usuario de inmediato (contacto sin guardar o servicio caído).
    Se hace ANTES de pedir confirmación para no confirmar algo que no se puede ejecutar.
    """
    name_param, field, label, example = CONTACT_TOOLS[tool]
    name = str(params.get(name_param, "")).strip()
    try:
        async with httpx.AsyncClient(timeout=15.0) as client:
            r = await client.post(
                f"{AGENT_URLS['contact_resolve']}/execute",
                json={"tool": "contact_resolve", "params": {"name": name}, "internal_user_id": internal_user_id},
            )
        contact = r.json()
    except (httpx.HTTPError, ValueError):
        return None, {
            "type": "error",
            "reply": "El servicio de contactos no está disponible en este momento. Intenta de nuevo en unos minutos.",
        }
    if "error" in contact:
        return None, {"type": "error", "reply": f"No pude revisar tus contactos: {contact['error']}"}
    if contact.get("ambiguous"):
        # Con la agenda completa hay nombres repetidos: no se elige solo ni se pide confirmación
        options = contact["ambiguous"]
        shown = ", ".join(options[:5]) + (" y otros" if len(options) > 5 else "")
        action = "llamo" if tool == "phone_call" else "le escribo"
        return None, {
            "type": "info",
            "reply": f"Tengo varios contactos llamados {name}: {shown}. ¿A cuál {action}? "
                     f"Dime el nombre completo.",
        }
    if not contact.get("found"):
        return None, {
            "type": "info",
            "reply": f"No tengo guardado a '{name}'. Puedes decirme, por ejemplo: '{example.format(name=name)}'.",
        }
    if not contact.get(field):
        return None, {
            "type": "info",
            "reply": f"Tengo a {contact.get('name', name)} guardado, pero sin {label}. "
                     f"Puedes decirme, por ejemplo: '{example.format(name=name)}'.",
        }
    resolved = {**params, name_param: contact.get("name", name), field: contact[field]}
    if tool == "food_order":
        resolved["message"] = (
            f"Hola, quiero pedir: {params.get('order', '')}. "
            "¿Me confirman el total y el tiempo de entrega?"
        )
    return resolved, None


async def _resolve_place_params(params: dict, internal_user_id: str) -> dict:
    """Si el destino coincide con un lugar guardado, lo cambia por su dirección.

    Si no coincide, o agent_places no responde, el destino queda como lo dijo el usuario:
    un servicio caído no debe impedir navegar.
    """
    destination = str(params.get("destination", "")).strip()
    if not destination:
        return params
    try:
        async with httpx.AsyncClient(timeout=15.0) as client:
            r = await client.post(
                f"{AGENT_URLS['place_resolve']}/execute",
                json={"tool": "place_resolve", "params": {"name": destination}, "internal_user_id": internal_user_id},
            )
        place = r.json()
    except (httpx.HTTPError, ValueError):
        return params
    if place.get("found") and place.get("address"):
        return {**params, "destination": place["address"]}
    return params


@app.post("/process")
async def process(msg: IncomingMessage):
    # En pausa no se llama al Planner ni se ejecuta nada pendiente
    if paused := _paused_response(msg.internal_user_id):
        _log_activity(msg.internal_user_id, "assistant", "denied")
        return paused

    pending_action = pending.get_pending(msg.internal_user_id)
    if pending_action:
        verdict = pending.classify_confirmation(msg.message)
        if verdict == "yes":
            pending.clear_pending(msg.internal_user_id)
            # El cuidador pudo desactivar el servicio mientras esperaba la confirmación
            tool, params = pending_action["tool"], pending_action["params"]
            if policy_evaluate(tool, msg.internal_user_id)["allowed"] is False:
                _log_activity(msg.internal_user_id, tool, "denied")
                return {"type": "denied", "reply": _blocked_reply(msg.internal_user_id)}
            if tool in DEVICE_TOOLS:
                reply = _device_action(tool, params)
            else:
                reply = await _execute_tool(tool, params, msg.internal_user_id)
            return _logged(reply, msg.internal_user_id, tool, "confirmed", params)
        if verdict == "no":
            pending.clear_pending(msg.internal_user_id)
            return {"type": "info", "reply": "Listo, cancelé esa acción."}
        return {
            "type": "confirmation",
            "reply": f"Tenés una acción pendiente de confirmar: {pending_action['summary']} Respondé 'sí' o 'no'.",
            "summary": pending_action["summary"],
        }

    # plan_action es síncrono y puede tardar si Gemini está saturado: se corre en un hilo
    # para no bloquear a las demás peticiones del Orchestrator
    decision = await asyncio.to_thread(plan_action, msg.message, AVAILABLE_TOOLS)

    if not isinstance(decision, dict) or decision.get("error") == "llm_invalid":
        return {"type": "info", "reply": NOT_UNDERSTOOD_REPLY}

    reply = await _handle_decision(decision, msg)

    # Si el mensaje pedía varias cosas, solo se hizo la primera: se le avisa a la persona
    if decision.get("extra_actions"):
        if reply.get("type") == "result":
            reply["reply"] += " " + EXTRA_ACTIONS_NOTE
        elif reply.get("type") == "confirmation":
            reply["reply"] += " " + EXTRA_ACTIONS_NOTE_PENDING
    return reply


async def _handle_decision(decision: dict, msg: IncomingMessage) -> dict:
    """Lo que se hace con la decisión del planner: contacto/lugar, política, confirmación y ejecución."""
    if decision.get("error") == "llm_unavailable":
        return {"type": "error", "reply": SATURATED_REPLY}

    if decision.get("out_of_scope"):
        return {"type": "info", "reply": "Ese tema está fuera de lo que este asistente puede ayudarte a resolver."}

    tool = decision.get("tool")
    if not tool:
        return {"type": "info", "reply": "No encontré una acción para hacer eso todavía."}

    params = decision.get("params", {})

    # La política va primero: si el cuidador desactivó el servicio, no tiene sentido
    # buscar el contacto ni pedir confirmación
    policy = policy_evaluate(tool, msg.internal_user_id)
    if policy["allowed"] is False:
        if policy["reason"] != "herramienta_no_reconocida":
            _log_activity(msg.internal_user_id, tool, "denied")
        if policy["reason"] == "bloqueado_por_cuidador":
            return {"type": "denied", "reply": _blocked_reply(msg.internal_user_id)}
        if policy["reason"] == "riesgo_bloqueado":
            return {"type": "denied", "reply": "Esa acción está bloqueada por su nivel de riesgo."}
        return {"type": "denied", "reply": "No encontré una acción para hacer eso todavía."}

    if tool in CONTACT_TOOLS:
        params, early_reply = await _resolve_contact_params(tool, params, msg.internal_user_id)
        if early_reply:
            return early_reply

    if tool in PLACE_TOOLS:
        params = await _resolve_place_params(params, msg.internal_user_id)

    if policy["allowed"] == "requiere_confirmacion":
        summary = _summarize_action(tool, params)
        pending.save_pending(msg.internal_user_id, tool, params, summary)
        return {
            "type": "confirmation",
            "reply": f"¿Confirmás esta acción? {summary} Respondé 'sí' o 'no'.",
            "summary": summary,
        }

    if tool in DEVICE_TOOLS:
        return _logged(_device_action(tool, params), msg.internal_user_id, tool, "done", params)

    if tool == "chat":
        answer = params.get("answer", "¡Hola! ¿En qué puedo ayudarte?")
        return {"type": "info", "reply": answer}

    reply = await _execute_tool(tool, params, msg.internal_user_id)
    return _logged(reply, msg.internal_user_id, tool, "done", params)


@app.post("/contacts/import")
async def contacts_import(req: ContactsImportRequest):
    """Importa un lote de contactos del teléfono. Pasa por el Policy Engine y por agent_contacts."""
    if len(req.contacts) > MAX_IMPORT_CONTACTS:
        return {"type": "error", "reply": f"Envía los contactos en grupos de máximo {MAX_IMPORT_CONTACTS}."}
    # Importar contactos es agregar contactos: se valida el mismo permiso que contact_add
    policy = policy_evaluate("contact_add", req.internal_user_id)
    if policy["allowed"] is False:
        return {"type": "denied", "reply": _blocked_reply(req.internal_user_id)}

    try:
        async with httpx.AsyncClient(timeout=30.0) as client:
            r = await client.post(
                f"{AGENT_URLS['contact_import']}/execute",
                json={
                    "tool": "contact_import",
                    "params": {"contacts": [c.model_dump() for c in req.contacts]},
                    "internal_user_id": req.internal_user_id,
                },
            )
        result = r.json()
    except (httpx.HTTPError, ValueError):
        return {"type": "error", "reply": "El servicio de contactos no está disponible en este momento. Intenta de nuevo en unos minutos."}

    if "error" in result:
        return {"type": "error", "reply": result["error"]}
    return {
        "type": "result",
        "reply": result.get("result", ""),
        "imported": result.get("imported", 0),
        "skipped": result.get("skipped", 0),
    }


async def _contact_book(tool: str, params: dict, internal_user_id: str):
    """Operación de la app sobre la agenda, traducida a códigos HTTP."""
    try:
        async with httpx.AsyncClient(timeout=30.0) as client:
            r = await client.post(
                f"{AGENT_URLS['contact_add']}/execute",
                json={"tool": tool, "params": params, "internal_user_id": internal_user_id},
            )
        result = r.json()
    except (httpx.HTTPError, ValueError):
        result = {"error": "unavailable"}
    if "error" in result:
        return JSONResponse(
            status_code=503,
            content={"type": "error", "reply": "El servicio de contactos no está disponible en este momento. Intenta de nuevo en unos minutos."},
        )
    if "errors" in result:
        return _validation_error(result["errors"])
    if result.get("not_found"):
        return JSONResponse(status_code=404, content={"type": "error", "reply": "Ese contacto ya no existe."})
    return {"type": "result", "reply": "", **result}


async def _change_contacts(tool: str, params: dict, internal_user_id: str):
    # Cambiar la agenda exige el mismo permiso que contact_add, igual que importar
    if policy_evaluate("contact_add", internal_user_id)["allowed"] is False:
        return {"type": "denied", "reply": _blocked_reply(internal_user_id)}
    return await _contact_book(tool, params, internal_user_id)


# POST para que lo buscado no quede escrito en la URL
@app.post("/contacts/search")
async def contacts_search(req: ContactsQuery):
    return await _contact_book("contact_book_list", req.model_dump(exclude={"internal_user_id"}), req.internal_user_id)


@app.post("/contacts")
async def contacts_add(req: ContactCreate):
    return await _change_contacts("contact_book_add", req.model_dump(exclude={"internal_user_id"}), req.internal_user_id)


@app.patch("/contacts/{contact_id}")
async def contacts_update(contact_id: str, req: ContactUpdate):
    params = {"id": contact_id, "relation": req.relation, "important": req.important}
    return await _change_contacts("contact_book_update", params, req.internal_user_id)


@app.delete("/contacts/{contact_id}")
async def contacts_delete(contact_id: str, internal_user_id: str):
    return await _change_contacts("contact_book_delete", {"id": contact_id}, internal_user_id)


@app.post("/document")
async def document(req: DocumentRequest):
    """Lee un PDF que subió la app: agent_file extrae el texto y Gemini responde solo con ese texto."""
    if paused := _paused_response(req.internal_user_id):
        _log_activity(req.internal_user_id, "assistant", "denied")
        return paused
    policy = policy_evaluate("document_query", req.internal_user_id)
    # Si el cuidador puso Documentos en "confirmar", la confirmación ya se pidió en el chat
    if policy["allowed"] is False:
        _log_activity(req.internal_user_id, "document_query", "denied")
        return {"type": "denied", "reply": _blocked_reply(req.internal_user_id)}

    try:
        # Timeout mayor que el de las demás llamadas: extraer texto de un PDF grande puede tardar
        async with httpx.AsyncClient(timeout=60.0) as client:
            r = await client.post(
                f"{AGENT_URLS['document_extract']}/execute",
                json={
                    "tool": "document_extract",
                    "params": {"file_b64": req.file_b64, "filename": req.filename},
                    "internal_user_id": req.internal_user_id,
                },
            )
        extracted = r.json()
    except (httpx.HTTPError, ValueError):
        return {"type": "error", "reply": "El servicio de documentos no está disponible en este momento. Intenta de nuevo en unos minutos."}

    if "error" in extracted:
        return {"type": "error", "reply": extracted["error"]}

    text = extracted.get("result", "").strip()
    if not text:
        return {"type": "info", "reply": "Ese PDF parece ser una imagen escaneada; todavía no puedo leer ese tipo de documento."}

    # El cliente de Gemini es síncrono: se corre en un hilo para no bloquear al Orchestrator
    answer = await asyncio.to_thread(answer_from_document, text, req.question, req.filename)
    if answer is None:
        return {"type": "error", "reply": SATURATED_REPLY}

    if extracted.get("truncated"):
        answer += "\n\n(El documento es muy largo; solo leí la primera parte.)"
    return {"type": "result", "reply": answer}


def _validation_error(errors: dict) -> JSONResponse:
    return JSONResponse(
        status_code=422,
        content={
            "type": "validation_error",
            "reply": "Revisa los datos marcados y vuelve a intentar.",
            "errors": errors,
        },
    )


@app.get("/activity")
def get_activity(internal_user_id: str, limit: int = 10):
    return {"type": "result", "reply": "", **activity_log.recent(internal_user_id, limit)}


@app.get("/config")
def get_config(internal_user_id: str):
    """Perfil del adulto mayor y estado de cada servicio del catálogo."""
    return caregiver_config.get_config(internal_user_id)


@app.put("/config")
def put_config(req: ConfigUpdate):
    """Guarda la configuración del cuidador. La validación (y el piso del sistema) viven aquí."""
    if caregiver_config.is_pause_only(req.profile, req.services):
        paused = req.profile["assistant_paused"]
        if not isinstance(paused, bool):
            return _validation_error({"assistant_paused": caregiver_config.PAUSE_ERROR})
        return {**caregiver_config.save_pause(req.internal_user_id, paused), "avisos": []}
    clean, errors = caregiver_config.validate({"profile": req.profile, "services": req.services})
    if errors:
        return _validation_error(errors)
    result = caregiver_config.save_config(req.internal_user_id, clean, source="app")
    result["avisos"] = clean["avisos"]
    return result


@app.post("/document/match")
async def document_match(req: DocumentMatchRequest):
    """Elige entre nombres de PDF (nunca su contenido) el que la persona quiso decir."""
    if paused := _paused_response(req.internal_user_id):
        return paused
    policy = policy_evaluate("document_query", req.internal_user_id)
    if policy["allowed"] is False:
        return {"type": "denied", "reply": _blocked_reply(req.internal_user_id)}

    # Se recortan la lista y cada nombre: es entrada de la app y va a un LLM
    names = [n.strip()[:200] for n in req.names if isinstance(n, str) and n.strip()][:MAX_MATCH_NAMES]
    query = req.query.strip()[:200]
    if not names or not query:
        return {"type": "info", "reply": "", "match": None}

    chosen = await asyncio.to_thread(match_document_name, query, names)
    if chosen is None:
        return {"type": "error", "reply": SATURATED_REPLY}
    if chosen is NO_MATCH:
        return {"type": "info", "reply": "", "match": None}
    return {"type": "result", "reply": "", "match": chosen}
