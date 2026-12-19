package io.github.rakiir.universalremote.core.backup

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class BackupFormatException(message: String) : IllegalArgumentException(message)

object BackupCodec {
    const val FORMAT_ID = "universal-remote-backup"
    const val CURRENT_FORMAT_VERSION = 1

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(document: BackupDocument): String =
        json.encodeToString(BackupDocument.serializer(), document)

    fun decode(text: String): BackupDocument {
        val root = try {
            json.parseToJsonElement(text).jsonObject
        } catch (e: SerializationException) {
            throw BackupFormatException("This file is not a Universal Remote backup")
        } catch (e: IllegalArgumentException) {
            throw BackupFormatException("This file is not a Universal Remote backup")
        }
        val format = root["format"]?.jsonPrimitive?.content
        if (format != FORMAT_ID) throw BackupFormatException("This file is not a Universal Remote backup")
        val version = runCatching { root["formatVersion"]!!.jsonPrimitive.int }
            .getOrElse { throw BackupFormatException("Backup has no format version") }
        if (version > CURRENT_FORMAT_VERSION) {
            throw BackupFormatException("This backup was made by a newer version of the app (format $version)")
        }
        if (version < 1) throw BackupFormatException("Unknown backup format version $version")
        val migrated = migrate(root, version)
        return try {
            json.decodeFromJsonElement(BackupDocument.serializer(), migrated)
        } catch (e: SerializationException) {
            throw BackupFormatException("Backup is damaged: ${e.message}")
        } catch (e: IllegalArgumentException) {
            throw BackupFormatException("Backup is damaged: ${e.message}")
        }
    }

    /** Upgrades older backup structures step by step. Add a branch for each new version. */
    private fun migrate(root: JsonObject, fromVersion: Int): JsonObject {
        var current = root
        var version = fromVersion
        while (version < CURRENT_FORMAT_VERSION) {
            current = when (version) {
                // 1 -> 2 would go here.
                else -> current
            }
            version++
        }
        return current
    }

    fun encryptCredentials(credentials: Map<String, String>, password: CharArray): EncryptedPayload {
        val plaintext = json.encodeToString(CredentialBundle.serializer(), CredentialBundle(credentials)).toByteArray()
        try {
            return PasswordCrypto.encrypt(plaintext, password)
        } finally {
            plaintext.fill(0)
        }
    }

    fun decryptCredentials(payload: EncryptedPayload, password: CharArray): Map<String, String> {
        val bytes = PasswordCrypto.decrypt(payload, password)
        try {
            return json.decodeFromString(CredentialBundle.serializer(), String(bytes)).credentials
        } finally {
            bytes.fill(0)
        }
    }
}
