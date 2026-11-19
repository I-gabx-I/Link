package com.example.link.data

import java.text.Normalizer

// Minúsculas y sin tildes, para comparar textos al buscar ("póliza" coincide con "poliza").
fun String.normalizedForSearch(): String =
    Normalizer.normalize(trim(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase()
