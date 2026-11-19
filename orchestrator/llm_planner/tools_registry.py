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
        "description": "Guarda un contacto nuevo o agrega datos a uno existente, para poder escribirle o llamarle después. Requiere params: 'name' (cómo lo va a llamar el usuario) y al menos uno de: 'phone' (número de teléfono tal como lo dijo el usuario) o 'telegram_username' (usuario de Telegram, sin el @).",
    },
    {
        "name": "contact_list",
        "description": "Dice qué contactos tiene guardados el usuario. Úsala cuando pregunte a quiénes tiene guardados o quiénes están en su agenda de contactos. No requiere params.",
    },
    {
        "name": "whatsapp_send",
        "description": "Prepara un mensaje de WhatsApp para un contacto YA GUARDADO. Úsala cuando el usuario diga 'mándale un WhatsApp', 'escríbele por WhatsApp' o similar. Requiere params: 'contact' (el nombre guardado) y 'message' (el texto del mensaje, en primera persona como lo diría el usuario).",
    },
    {
        "name": "phone_call",
        "description": "Prepara una llamada telefónica a un contacto YA GUARDADO. Úsala cuando el usuario diga 'llama a', 'llámale a' o 'marca a'. Requiere params: 'contact' (el nombre guardado).",
    },
    {
        "name": "telegram_send",
        "description": "Prepara un mensaje de Telegram para un contacto YA GUARDADO. Úsala solo si el usuario pide Telegram; si pide WhatsApp usa 'whatsapp_send'. Requiere params: 'contact' (el nombre guardado) y 'message' (el texto).",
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

    {
        "name": "document_query",
        "description": "Busca un PDF en el teléfono del usuario y responde una pregunta sobre él o lo resume. Úsala cuando pida leer, buscar o resumir un documento o PDF (seguro, contrato, receta, factura). Requiere params: 'query' (nombre o palabra del archivo, por ejemplo 'seguro') y 'question' (lo que quiere saber; si solo pide resumirlo, 'Haz un resumen breve').",
    },
    {
        "name": "flashlight",
        "description": "Prende o apaga la linterna del teléfono. Úsala cuando pida prender, encender, apagar la linterna o 'una luz'. Requiere params: 'state' ('on' para prender, 'off' para apagar). No es lo mismo que abrir la cámara.",
    },
    {
        "name": "camera_open",
        "description": "Abre la cámara del teléfono para tomar una foto. Úsala cuando pida abrir la cámara o tomar una foto. NO sirve para la linterna ni para leer lo que hay en una foto. No requiere params.",
    },
    {
        "name": "weather_get",
        "description": "Dice el clima de hoy y mañana (temperatura y probabilidad de lluvia). Úsala cuando pregunte si va a llover, el clima, la temperatura o si hace frío o calor. Opcional: 'place' (el lugar, por ejemplo 'Antigua'; si no menciona lugar, no lo pongas).",
    },
    {
        "name": "place_add",
        "description": "Guarda un lugar con nombre (casa, hospital, trabajo, la iglesia) y su dirección, para poder ir después diciendo solo el nombre. Úsala cuando diga 'guarda mi casa', 'mi casa queda en' o similar. Requiere params: 'name' (cómo lo llama el usuario) y 'address' (la dirección tal como la dijo).",
    },
    {
        "name": "place_list",
        "description": "Dice qué lugares tiene guardados el usuario (casa, hospital, etc.). No requiere params.",
    },
    {
        "name": "food_order",
        "description": "Prepara un pedido de comida por WhatsApp a un restaurante YA GUARDADO como contacto. Úsala cuando el usuario quiera pedir comida, una pizza o a domicilio de un restaurante. Requiere params: 'restaurant' (el nombre del restaurante tal como lo dijo, por ejemplo 'Castor's') y 'order' (qué quiere pedir, por ejemplo '1 pizza grande de pepperoni').",
    },

]
