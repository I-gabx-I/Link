import os
import firebase_admin
from firebase_admin import credentials, firestore

cred_path = os.getenv("FIREBASE_CREDENTIALS_PATH")
cred = credentials.Certificate(cred_path)
firebase_admin.initialize_app(cred)

db = firestore.client()

def _resolve_by(field: str, value) -> str:
    """
    Busca al usuario por un identificador externo (Telegram, app, etc.).
    Si no existe, lo crea. Devuelve el internal_user_id (doc ID de Firestore).
    """
    users_ref = db.collection("users")
    existing = list(users_ref.where(field, "==", value).limit(1).stream())

    if existing:
        return existing[0].id

    new_user = users_ref.document()
    new_user.set({
        field: value,
        "profile": "standard",  # estándar por defecto; "assisted" se asigna manualmente después
    })
    return new_user.id


def resolve_user(telegram_user_id: int) -> str:
    return _resolve_by("telegram_user_id", telegram_user_id)


def resolve_firebase_user(uid: str, install_id: str | None = None, email: str | None = None) -> str:
    """
    Usuario interno de una cuenta de Firebase. La primera cuenta que entra en una instalación
    ya usada se queda con su documento (configuración, contactos, notas y permisos).
    """
    users_ref = db.collection("users")
    extra = {"email": email} if email else {}

    existing = list(users_ref.where("firebase_uid", "==", uid).limit(1).stream())
    if existing:
        if email and existing[0].to_dict().get("email") != email:
            existing[0].reference.set(extra, merge=True)
        return existing[0].id

    if install_id:
        for doc in users_ref.where("app_install_id", "==", install_id).stream():
            if not doc.to_dict().get("firebase_uid"):
                doc.reference.set({"firebase_uid": uid, **extra}, merge=True)
                return doc.id

    new_user = users_ref.document()
    new_user.set({"firebase_uid": uid, "profile": "standard", **extra})
    return new_user.id
