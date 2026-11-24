package com.cycoel.gymtracker.data.backup

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Strict `kotlinx.serialization.json` codec for `.gymbackup` archive entries.
 */
object BackupJsonCodec {

    val json: Json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = false
        explicitNulls = true
        prettyPrint = false
    }

    inline fun <reified T> encodeToUtf8Bytes(value: T): ByteArray =
        json.encodeToString(value).toByteArray(Charsets.UTF_8)

    inline fun <reified T> decodeFromUtf8Bytes(bytes: ByteArray): T =
        json.decodeFromString(bytes.toString(Charsets.UTF_8))
}
