"""Configuración del cuidador: perfil del adulto mayor + qué servicios puede usar y cómo.

La app solo muestra y envía; todas las reglas se validan AQUÍ, en el servidor.
Regla central (piso del sistema): el cuidador puede endurecer, nunca aflojar.
"""
from datetime import datetime, timezone

from policy_engine.policy import db, RISK_LEVELS, get_or_create_permissions
from policy_engine import pending_actions
from policy_engine.services import SERVICES, SERVICES_BY_ID, HIDDEN_TOOLS

VALID_MODES = ("auto", "confirm")
USAGE_MODES = ("personal", "caregiver")
DEFAULT_USAGE_MODE = "caregiver"
PAUSE_ERROR = "La pausa del asistente debe ser verdadero o falso."


def _usage_mode(data: dict) -> str:
    mode = data.get("usage_mode")
    return mode if mode in USAGE_MODES else DEFAULT_USAGE_MODE


def _user_data(internal_user_id: str) -> dict:
    user = db.collection("users").document(internal_user_id).get()
    return user.to_dict() if user.exists else {}


def get_usage_mode(internal_user_id: str) -> str:
    return _usage_mode(_user_data(internal_user_id))


def get_assistant_state(internal_user_id: str) -> tuple[bool, str]:
    """(en_pausa, modo_de_uso), con una sola lectura."""
    data = _user_data(internal_user_id)
    return data.get("assistant_paused") is True, _usage_mode(data)


def _reason(service: dict, usage_mode: str) -> str:
    if usage_mode == "personal":
        return service.get("motivo_personal", service["motivo"])
    return service["motivo"]


def _is_locked(service: dict) -> bool:
    """Riesgo 3 o más: siempre pide confirmación, el cuidador no puede aflojarlo."""
    return service["riesgo_max"] >= 3


def _service_state(service: dict, permissions: dict) -> dict:
    tools = service["tools"]
    granted = set(permissions["granted_tools"])
    confirm = set(permissions["confirm_tools"])
    locked = _is_locked(service)
    return {
        "enabled": all(t in granted for t in tools),
        "mode": "confirm" if locked or all(t in confirm for t in tools) else "auto",
        "mode_locked": locked,
    }


def get_config(internal_user_id: str) -> dict:
    data = _user_data(internal_user_id)
    permissions = get_or_create_permissions(internal_user_id)
    usage_mode = _usage_mode(data)
    return {
        "profile": {
            "senior_name": data.get("senior_name", ""),
            "preferred_name": data.get("preferred_name", ""),
            "setup_completed": bool(data.get("setup_completed", False)),
            "usage_mode": usage_mode,
            "assistant_paused": data.get("assistant_paused") is True,
        },
        "services": [
            {
                "id": s["id"],
                "nombre": s["nombre"],
                "descripcion": s["descripcion"],
                "riesgo_max": s["riesgo_max"],
                "motivo": _reason(s, usage_mode) if _is_locked(s) else "",
                **_service_state(s, permissions),
            }
            for s in SERVICES
        ],
    }


def _validate_name(value, field: str, min_len: int, max_len: int, errors: dict, empty_msg: str, label: str):
    """Devuelve el texto recortado, o None si es inválido (y agrega el error)."""
    if not isinstance(value, str) or not value.strip():
        errors[field] = empty_msg
        return None
    value = " ".join(value.split())  # recorta y junta espacios repetidos
    if len(value) < min_len:
        errors[field] = f"{label} debe tener al menos {min_len} letras."
        return None
    if len(value) > max_len:
        errors[field] = f"{label} no puede pasar de {max_len} caracteres."
        return None
    return value


def validate(payload: dict) -> tuple[dict, dict]:
    """Valida el PUT. Devuelve (datos_limpios, errores). Con errores no se guarda nada."""
    errors: dict[str, str] = {}
    clean = {"profile": {}, "services": [], "avisos": []}

    profile = payload.get("profile")
    if not isinstance(profile, dict):
        errors["profile"] = "Faltan los datos del perfil."
        profile = {}

    usage_mode = profile.get("usage_mode")
    if usage_mode is not None and usage_mode not in USAGE_MODES:
        errors["usage_mode"] = "El modo de uso debe ser «personal» o «caregiver»."
        usage_mode = None
    personal = usage_mode == "personal"

    senior = _validate_name(profile.get("senior_name"), "senior_name", 2, 60, errors, "Escribe el nombre completo.", "El nombre completo")
    raw_preferred = profile.get("preferred_name")
    if raw_preferred is None or raw_preferred == "":
        # Si no viene, se usa el nombre completo (recortado al máximo permitido)
        preferred = senior[:30].rstrip() if senior else None
    else:
        preferred = _validate_name(
            raw_preferred, "preferred_name", 1, 30, errors,
            "Escribe cómo quieres que te llamen." if personal else "Escribe cómo quieres que lo llamen.",
            "El nombre con el que te llamarán" if personal else "El nombre con el que lo llamarán",
        )
    setup_completed = profile.get("setup_completed")
    if setup_completed is not None and not isinstance(setup_completed, bool):
        errors["setup_completed"] = "El estado de la configuración debe ser verdadero o falso."
        setup_completed = None
    paused = profile.get("assistant_paused")
    if paused is not None and not isinstance(paused, bool):
        errors["assistant_paused"] = PAUSE_ERROR
        paused = None
    clean["profile"] = {
        "assistant_paused": paused,
        "senior_name": senior,
        "preferred_name": preferred,
        "setup_completed": setup_completed,
        "usage_mode": usage_mode,  # None = no cambiar el guardado
    }

    services = payload.get("services")
    if not isinstance(services, list):
        errors["services"] = "Falta la lista de servicios."
        services = []
    seen = set()
    for item in services:
        sid = item.get("id") if isinstance(item, dict) else None
        if not isinstance(sid, str) or sid not in SERVICES_BY_ID:
            errors["services"] = f"El servicio '{sid}' no existe."
            continue
        key = f"services.{sid}"
        if sid in seen:
            errors[key] = "Este servicio viene repetido."
            continue
        seen.add(sid)
        service = SERVICES_BY_ID[sid]
        enabled, mode = item.get("enabled"), item.get("mode")
        if not isinstance(enabled, bool):
            errors[key] = f"Indica si '{service['nombre']}' está activado o no."
            continue
        if mode not in VALID_MODES:
            errors[key] = f"El modo de '{service['nombre']}' debe ser automático o pedir confirmación."
            continue
        if enabled and service["riesgo_max"] >= 5:
            errors[key] = f"'{service['nombre']}' está bloqueado por seguridad y no se puede activar."
            continue
        if mode == "auto" and _is_locked(service):
            # Piso del sistema: no se afloja. Se corrige y se informa, no es un error.
            mode = "confirm"
            clean["avisos"].append(
                f"{service['nombre']} siempre pide confirmación {_reason(service, usage_mode or DEFAULT_USAGE_MODE)}. "
                "Lo dejé en «Pedir confirmación»."
            )
        clean["services"].append({"id": sid, "enabled": enabled, "mode": mode})
    return clean, errors


def _diff(before: dict, after: dict) -> dict:
    """Qué cambió entre dos configuraciones (formato de GET), para el registro de cambios."""
    changes: dict = {}
    profile = {
        k: {"antes": before["profile"][k], "ahora": after["profile"][k]}
        for k in ("senior_name", "preferred_name", "setup_completed", "usage_mode", "assistant_paused")
        if before["profile"][k] != after["profile"][k]
    }
    if profile:
        changes["perfil"] = profile
    old = {s["id"]: s for s in before["services"]}
    habilitados, deshabilitados, modos = [], [], []
    for s in after["services"]:
        o = old[s["id"]]
        if s["enabled"] and not o["enabled"]:
            habilitados.append(s["id"])
        if not s["enabled"] and o["enabled"]:
            deshabilitados.append(s["id"])
        if s["mode"] != o["mode"]:
            modos.append({"servicio": s["id"], "antes": o["mode"], "ahora": s["mode"]})
    if habilitados:
        changes["servicios_habilitados"] = habilitados
    if deshabilitados:
        changes["servicios_deshabilitados"] = deshabilitados
    if modos:
        changes["cambios_de_modo"] = modos
    return changes


def save_config(internal_user_id: str, clean: dict, source: str = "app") -> dict:
    """Guarda una configuración ya validada y registra el cambio. Devuelve la config nueva."""
    before = get_config(internal_user_id)
    permissions = get_or_create_permissions(internal_user_id)
    granted = set(permissions["granted_tools"])
    confirm = set(permissions["confirm_tools"])

    for s in clean["services"]:
        tools = SERVICES_BY_ID[s["id"]]["tools"]
        if s["enabled"]:
            granted.update(tools)
        else:
            granted.difference_update(tools)
        # Solo se guardan como "confirm_tools" los servicios que el cuidador endureció.
        # Los de riesgo >= 3 ya piden confirmación siempre por la política.
        if s["mode"] == "confirm" and not _is_locked(SERVICES_BY_ID[s["id"]]):
            confirm.update(tools)
        else:
            confirm.difference_update(tools)
    granted.update(HIDDEN_TOOLS)  # chat y echo nunca se bloquean

    now = datetime.now(timezone.utc)
    profile = clean["profile"]
    user_update = {
        "senior_name": profile["senior_name"],
        "preferred_name": profile["preferred_name"],
        "updated_at": now.isoformat(),
    }
    if profile["setup_completed"] is not None:
        user_update["setup_completed"] = profile["setup_completed"]
    if profile["usage_mode"] is not None:
        user_update["usage_mode"] = profile["usage_mode"]
    if profile["assistant_paused"] is not None:
        user_update["assistant_paused"] = profile["assistant_paused"]
        if profile["assistant_paused"]:
            pending_actions.clear_pending(internal_user_id)
    db.collection("users").document(internal_user_id).set(user_update, merge=True)
    db.collection("permissions").document(internal_user_id).set({
        "granted_tools": sorted(granted),
        "confirm_tools": sorted(confirm),
        # Para que sync_permissions no vuelva a habilitar lo que el cuidador desactivó
        "known_tools": sorted(RISK_LEVELS.keys()),
    }, merge=True)

    return _audit(internal_user_id, before, now, source)


def _audit(internal_user_id: str, before: dict, now: datetime, source: str) -> dict:
    after = get_config(internal_user_id)
    # Registro de cambios: solo se agrega, nunca se edita ni se borra
    db.collection("config_audit").document(internal_user_id).collection("items").add({
        "at": now.isoformat(),
        "source": source,
        "changes": _diff(before, after),
    })
    return after


def is_pause_only(profile, services) -> bool:
    """Pausar o reactivar no depende de que el resto de la configuración sea válida."""
    return services is None and isinstance(profile, dict) and set(profile) == {"assistant_paused"}


def save_pause(internal_user_id: str, paused: bool, source: str = "app") -> dict:
    before = get_config(internal_user_id)
    now = datetime.now(timezone.utc)
    db.collection("users").document(internal_user_id).set(
        {"assistant_paused": paused, "updated_at": now.isoformat()}, merge=True
    )
    if paused:
        # Un "sí" posterior a la reactivación no debe ejecutar algo pedido antes de la pausa
        pending_actions.clear_pending(internal_user_id)
    return _audit(internal_user_id, before, now, source)
