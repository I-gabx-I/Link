from fastapi import Header, HTTPException
from firebase_admin import auth

import identity  # noqa: F401  (inicializa Firebase Admin)


def verify_token(authorization: str = Header(default="")) -> dict:
    """Dependencia de /app/*: devuelve los datos del ID token de Firebase."""
    scheme, _, token = authorization.partition(" ")
    if scheme.lower() != "bearer" or not token.strip():
        raise HTTPException(status_code=401, detail="No autenticado")
    try:
        # Margen por el desfase de reloj entre el contenedor y Google
        return auth.verify_id_token(token.strip(), clock_skew_seconds=10)
    except auth.CertificateFetchError:
        # No es culpa del token: con 401 la app cerraría la sesión
        raise HTTPException(status_code=503, detail="No pude verificar la sesión") from None
    except (ValueError, auth.InvalidIdTokenError, auth.UserDisabledError):
        raise HTTPException(status_code=401, detail="No autenticado") from None
