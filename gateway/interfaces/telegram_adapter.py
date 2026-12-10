import os
import httpx
from telegram import Update, Bot
from identity import resolve_user

TOKEN = (os.getenv("TELEGRAM_BOT_TOKEN") or "").strip()
ORCHESTRATOR_URL = os.getenv("ORCHESTRATOR_URL", "http://orchestrator:8001")

bot = Bot(token=TOKEN) if TOKEN else None


async def handle_update(data: dict) -> bool:
    if bot is None:
        return False

    update = Update.de_json(data, bot)

    if not (update.message and update.message.text):
        return True

    user_message = update.message.text
    telegram_user_id = update.message.from_user.id
    chat_id = update.message.chat_id

    internal_user_id = resolve_user(telegram_user_id)

    try:
        async with httpx.AsyncClient(timeout=30.0) as client:
            response = await client.post(
                f"{ORCHESTRATOR_URL}/process",
                json={"message": user_message, "internal_user_id": internal_user_id},
            )
            response.raise_for_status()
            reply = response.json().get("reply", "El orquestador no devolvió respuesta.")
    except httpx.HTTPError as e:
        reply = f"Error hablando con el orquestador: {e}"

    await bot.send_message(chat_id=chat_id, text=reply)
    return True
