package com.deutschmeister.desktop

import java.util.Base64

internal fun decodeSpeechRecord(line: String, prefix: String): String? {
    if (!line.startsWith(prefix)) return null
    return runCatching { String(Base64.getDecoder().decode(line.removePrefix(prefix).trim()), Charsets.UTF_8) }
        .getOrNull()?.trim()?.takeIf { it.isNotEmpty() && it.none { ch -> ch.isISOControl() } }
}
internal fun parseVoiceRecords(stdout: String): List<String> = stdout.lineSequence()
    .mapNotNull { decodeSpeechRecord(it.removePrefix("\uFEFF"), "DM_VOICE:") }.distinct().toList()
