AVAILABLE_TOOLS = [
    {
        "name": "echo",
        "description": "Repite el mensaje recibido. Agente de prueba, útil para confirmar que el sistema responde.",
    },
    {
        "name": "chat",
        "description": "Responde SOLO saludos, cortesías, o preguntas sobre qué puede hacer este asistente. No se usa para conocimiento general, programación, ni temas ajenos a gestionar tareas personales.",
    },

    {
        "name": "calendar_read",
        "description": "Consulta los próximos eventos del calendario del usuario. Úsalo cuando pregunten qué tienen agendado, su agenda, o próximos eventos.",
    },
    {
        "name": "calendar_create",
        "description": (
            "Crea un evento nuevo en el calendario. Requiere params: "
            "'summary' (título del evento), 'date' (formato YYYY-MM-DD), "
            "'time' (formato 24 horas HH:MM). Opcional: 'duration_minutes' (por defecto 60). "
            "Si el usuario da una fecha relativa como 'mañana' o 'el jueves', calculala usando la fecha de hoy que te doy en tus instrucciones."
        ),
    },

    {
        "name": "file_read",
        "description": "Busca y lee un archivo por nombre o palabra clave dentro de los documentos guardados del usuario. Requiere params: 'query' (nombre o palabra clave a buscar).",
    },


    {
        "name": "contact_add",
        "description": "Guarda un contacto nuevo para poder enviarle mensajes después. Requiere params: 'name' (cómo lo va a llamar el usuario) y 'username' (su usuario de Telegram, sin el @).",
    },
    {
        "name": "telegram_send",
        "description": "Genera un link para enviarle un mensaje a un contacto YA GUARDADO por Telegram. Requiere params: 'contact' (el nombre guardado) y 'message' (el texto). Si el contacto no está guardado, primero hay que usar 'contact_add'.",
    },

    {
        "name": "navigate_to",
        "description": "Abre la ruta hacia un lugar en Google Maps o Waze. Úsala cuando el usuario quiera ir, llegar o saber cómo llegar a un lugar. Requiere params: 'destination' (el lugar, tal como lo dijo el usuario, por ejemplo 'Cayalá'). Opcional: 'app' ('waze' solo si el usuario pide Waze; si no, 'maps').",
    },

    {
        "name": "media_search",
        "description": "Busca música o videos para que el usuario los escuche o vea. Úsala cuando pida poner música, una canción, un artista o un video. Requiere params: 'query' (lo que quiere escuchar o ver). Opcional: 'service' ('spotify' solo si pide Spotify, 'youtube_music' solo si pide YouTube Music; si no, 'youtube').",
    },
    {
        "name": "note_add",
        "description": "Guarda una nota o recordatorio escrito que el usuario quiere conservar. Úsala cuando diga 'anota', 'apunta', 'guarda que' o similar. Requiere params: 'text' (lo que hay que anotar, sin la palabra 'anota').",
    },
    {
        "name": "note_list",
        "description": "Muestra las notas que el usuario guardó antes. Úsala cuando pregunte qué anotó o pida ver sus notas. No requiere params.",
    },

    {
        "name": "ride_request",
        "description": "Prepara un viaje en Uber desde donde está el usuario hacia un destino. Úsala cuando pida un Uber, un taxi o un carro para ir a algún lugar. Si solo quiere ver cómo llegar o la ruta, usa 'navigate_to'. Requiere params: 'destination' (el lugar, tal como lo dijo el usuario).",
    },


    {
        "name": "store_search",
        "description": "Busca una app, un juego o un libro en Google Play para que el usuario lo instale o lo compre. Úsala cuando pida descargar o buscar un juego, una aplicación o un libro. Requiere params: 'query' (lo que busca). Opcional: 'kind' ('all' si busca un libro o algo que no sea app o juego; si no, 'apps').",
    },

]