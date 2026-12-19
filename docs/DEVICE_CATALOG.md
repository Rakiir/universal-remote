# Device catalog

`app/src/main/assets/catalog/catalog.json` is the bundled, offline database of
protocols, categories, manufacturers, models and command sets. It ships inside
the APK and is loaded into Room on first launch (and again when an update ships
a higher `catalogVersion`). It is never downloaded.

## Structure

```jsonc
{
  "schemaVersion": 1,          // structure version understood by CatalogParser
  "catalogVersion": 1,         // bump on every content change so installed apps reload it
  "protocols": [ { "id", "name", "transport", "defaultPort", "discovery": [{"method": "SSDP|MDNS", "value"}],
                   "requiresCredentials", "allowsCustomCommands", "description" } ],
  "categories": [ { "id", "name" } ],
  "manufacturers": [ { "id", "name", "models": [ { "id", "name", "categoryId", "protocolIds": [],
                       "commandSetId", "capabilities": [], "notes" } ] } ],
  "commandSets": [ { "id", "protocolId", "commands": [ { "id", "label", "payload", "group" } ] } ]
}
```

`CatalogParser` validates ids are unique and every reference resolves, and
`CatalogTest` fails the build if the bundled file is invalid or names a
protocol that has no implementation.

## Adding a manufacturer or model

1. Add the manufacturer and model, pointing at an existing protocol and,
   if possible, an existing command set.
2. Bump `catalogVersion`.
3. Run `./gradlew :core:test`.
4. Cite your source for the commands in the pull request. Only use
   information you are allowed to redistribute under GPL-3.0-or-later
   (public protocol documentation, your own measurements). Never copy
   proprietary code databases.

## Adding a protocol

Protocols are code; see CONTRIBUTING.md. The catalog may only reference
protocols listed in `Protocols.IMPLEMENTED`.

## Current contents

| Protocol | Devices |
| --- | --- |
| `roku-ecp` (Roku External Control Protocol, HTTP 8060, SSDP `roku:ecp`) | Roku players and sticks; Roku TVs from TCL, Hisense, Sharp and others |
| `generic-http` (user-defined `METHOD /path` commands, mDNS `_http._tcp`) | Any device with a simple local HTTP API |
| `demo` (no I/O) | Demo TV |

## User customisation

Users can add their own devices (manual address), add custom commands to any
device, build custom remote layouts from any device's commands, and export or
import all of it as JSON (see BACKUP_FORMAT.md).
