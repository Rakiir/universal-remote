# Backup format

Exports are UTF-8 JSON files written to a location the user chooses with the
Android file picker. The format is portable and versioned.

```json
{
  "format": "universal-remote-backup",
  "formatVersion": 1,
  "createdAtEpochMillis": 1766145600000,
  "appVersion": "0.1.0",
  "devices": [
    {
      "id": "0b9c…", "name": "Living room", "categoryId": "streaming",
      "protocolId": "roku-ecp", "manufacturerId": "roku", "modelId": "roku-player",
      "host": "192.168.1.20", "port": 8060, "useTls": false, "favorite": true,
      "commands": [ { "id": "…", "label": "Netflix", "payload": "Lit_n" } ]
    }
  ],
  "remotes": [
    { "id": "…", "name": "Movie night", "deviceId": null, "columns": 3, "favorite": false,
      "buttons": [ { "id": "…", "position": 0, "label": "Home", "deviceId": "0b9c…", "commandPayload": "Home" } ] }
  ],
  "activities": [
    { "id": "…", "name": "Watch TV", "favorite": true,
      "steps": [ { "id": "…", "position": 0, "deviceId": "0b9c…", "label": "Home", "commandPayload": "Home", "delayMillis": 500 } ] }
  ],
  "preferences": { "theme_mode": "SYSTEM", "haptic_feedback": "true", "discover_on_open": "false" },
  "encryptedCredentials": null
}
```

## Versioning

- `format` must be `universal-remote-backup`.
- `formatVersion` is an integer. The app imports any version from 1 up to the
  version it knows (`BackupCodec.CURRENT_FORMAT_VERSION`) and migrates older
  structures step by step in `BackupCodec.migrate`. A file from a newer app
  version is refused with a clear message instead of being half-imported.
- Unknown fields are ignored, so adding optional fields does not need a new version.

## Credentials

Credentials are **never** written in plaintext. By default they are left out.
If the user turns on "Include saved credentials" and sets a password (minimum
8 characters), `encryptedCredentials` holds:

```json
{
  "kdf": "PBKDF2WithHmacSHA256", "iterations": 600000, "salt": "<base64, 16 bytes>",
  "cipher": "AES/GCM/NoPadding", "iv": "<base64, 12 bytes>", "ciphertext": "<base64>"
}
```

The plaintext is `{"credentials": {"<deviceId>": "<secret>"}}`, encrypted with
a 256-bit key derived from the password, with fixed associated data
`universal-remote-credentials-v1`. A wrong password is detected by the GCM tag.
The password is never stored.

## Import behaviour

Import merges: items are matched by `id` and updated in place; nothing that is
missing from the file is deleted. References to devices that do not exist
after the import are set to `null`. If the file contains encrypted credentials
and no password is given, everything else is imported and the credentials are
skipped.
