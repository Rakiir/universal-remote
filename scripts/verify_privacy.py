#!/usr/bin/env python3
"""Privacy verification for Universal Remote.

Checks, without needing network access:
  1. dependencies  - no analytics, advertising, tracking, crash-reporting, cloud
                     or Google Play Services library is in any lockfile or in a
                     Gradle dependency report; every runtime group is reviewed.
  2. permissions   - the merged release manifest declares only allow-listed
                     permissions and no advertising-ID or Play Services metadata.
  3. destinations  - source code contains no hard-coded internet URL.
  4. logging       - no log statement mentions a secret.
  5. backups       - Android cloud backup is disabled.

Usage:
  python3 scripts/verify_privacy.py [--deps-report FILE ...] [--manifest FILE]
                                    [--checklist OUT.md]

Exits non-zero if any check fails. With --checklist, writes a Markdown release
checklist with the result of every check (used by CI and release builds).
"""
from __future__ import annotations

import argparse
import glob
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
POLICY = json.loads((ROOT / "scripts" / "privacy_policy.json").read_text())
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"
SOURCE_DIRS = ["app/src/main", "core/src/main"]


class Check:
    def __init__(self, key: str, title: str):
        self.key, self.title = key, title
        self.problems: list[str] = []
        self.notes: list[str] = []
        self.skipped = False

    @property
    def ok(self) -> bool:
        return not self.problems


def coordinates_from_lockfiles() -> set[str]:
    coords = set()
    for lock in ROOT.glob("**/gradle.lockfile"):
        if "build" in lock.parts:
            continue
        for line in lock.read_text().splitlines():
            if line.startswith("#") or "=" not in line or line.startswith("empty="):
                continue
            gav, configs = line.split("=", 1)
            coords.add(f"{gav}|{configs}")
    return coords


DEP_LINE = re.compile(r"[-+\\| ]*[+\\]--- ([\w.\-]+):([\w.\-]+)(?::([\w.\-]+))?")


def coordinates_from_report(path: Path) -> set[str]:
    coords = set()
    for line in path.read_text(errors="replace").splitlines():
        m = DEP_LINE.match(line)
        if m:
            coords.add(f"{m.group(1)}:{m.group(2)}:{m.group(3) or ''}|report")
    return coords


def check_dependencies(reports: list[Path]) -> Check:
    check = Check("dependencies", "No tracking, advertising, analytics, crash-reporting, cloud or Play Services libraries in the dependency tree")
    coords = coordinates_from_lockfiles()
    if not coords:
        check.notes.append("No gradle.lockfile found; relying on dependency reports only.")
    for report in reports:
        coords |= coordinates_from_report(report)
    if not coords:
        check.problems.append("No dependency information found (no lockfiles and no --deps-report).")
        return check
    denied = [p.lower() for p in POLICY["denied_dependency_patterns"]]
    allowed = POLICY["allowed_dependency_groups"]
    unreviewed = set()
    runtime_groups = set()
    for entry in sorted(coords):
        gav, configs = entry.split("|", 1)
        lower = gav.lower()
        for pattern in denied:
            if lower.startswith(pattern) or f":{pattern}" in lower:
                check.problems.append(f"Denied dependency `{gav}` ({configs})")
        is_runtime = configs == "report" or "releaseRuntimeClasspath" in configs or configs.endswith("runtimeClasspath")
        if is_runtime:
            runtime_groups.add(gav)
            if not any(gav.startswith(a) for a in allowed):
                unreviewed.add(gav)
    for gav in sorted(unreviewed):
        check.problems.append(
            f"Runtime dependency `{gav}` is not in allowed_dependency_groups; review it and document it in THIRD_PARTY_LICENSES.md"
        )
    check.notes.append(f"{len(runtime_groups)} runtime artifacts scanned.")
    return check


def find_manifest(explicit: str | None) -> Path | None:
    if explicit:
        return Path(explicit)
    candidates = glob.glob(str(ROOT / "app/build/intermediates/merged_manifest/release/**/AndroidManifest.xml"), recursive=True)
    candidates += glob.glob(str(ROOT / "app/build/intermediates/merged_manifests/release/**/AndroidManifest.xml"), recursive=True)
    return Path(candidates[0]) if candidates else None


def check_permissions(explicit: str | None) -> Check:
    check = Check("permissions", "Only documented, necessary permissions are declared (merged release manifest)")
    manifest = find_manifest(explicit)
    if manifest is None or not manifest.exists():
        manifest = ROOT / "app/src/main/AndroidManifest.xml"
        check.notes.append("Merged manifest not found; checked the source manifest only. Run `./gradlew :app:processReleaseMainManifest` first for the full check.")
    tree = ET.parse(manifest)
    root = tree.getroot()
    allowed = set(POLICY["allowed_permissions"])
    suffixes = tuple(POLICY["allowed_permission_suffixes"])
    tools_node = "{http://schemas.android.com/tools}node"
    declared = []
    for tag in ("uses-permission", "uses-permission-sdk-23"):
        for el in root.iter(tag):
            if el.get(tools_node) == "remove":
                continue
            name = el.get(f"{ANDROID_NS}name")
            declared.append(name)
            if name not in allowed and not name.endswith(suffixes):
                check.problems.append(f"Permission `{name}` is not on the allow-list in scripts/privacy_policy.json")
    for el in root.iter("meta-data"):
        name = el.get(f"{ANDROID_NS}name") or ""
        if "com.google.android.gms" in name or "firebase" in name.lower() or "ads" in name.lower().split("."):
            check.problems.append(f"Unexpected meta-data `{name}`")
    for el in root.iter():
        name = el.get(f"{ANDROID_NS}name") or ""
        if el.tag in ("service", "receiver", "provider") and re.search(r"firebase|gms|crashlytics|analytics|ads\.", name, re.I):
            check.problems.append(f"Unexpected component `{name}`")
    check.notes.append("Declared: " + ", ".join(sorted(set(declared))))
    app = root.find("application")
    if app is not None and app.get(f"{ANDROID_NS}allowBackup") not in ("false", None):
        check.problems.append("android:allowBackup must be false (no automatic cloud backup)")
    return check


URL = re.compile(r"""\b(?:https?|wss?)://([^/\s"'`$:{}\]\)]+)""")


def source_files():
    for d in SOURCE_DIRS:
        for path in (ROOT / d).rglob("*"):
            if path.suffix in (".kt", ".java", ".xml", ".json", ".pro") and "build" not in path.parts:
                yield path


def check_destinations() -> Check:
    check = Check("destinations", "No hard-coded internet destinations in app or core sources")
    allowed = set(POLICY["allowed_url_hosts"])
    for path in source_files():
        for n, line in enumerate(path.read_text(errors="replace").splitlines(), 1):
            for host in URL.findall(line):
                host = host.lower()
                if host in allowed or re.match(r"^(10|127|192\.168|172\.(1[6-9]|2\d|3[01]))\.", host) or host.endswith(".local"):
                    continue
                check.problems.append(f"{path.relative_to(ROOT)}:{n} references `{host}`")
    return check


LOG_CALL = re.compile(r"\b(?:Log\.[vdiwe]|Log\.println|AppLog\.[iw]|println|System\.out\.print|Timber\.\w)\s*\((.*)")


def check_logging() -> Check:
    check = Check("logging", "No secrets (passwords, tokens, credentials) are written to logs")
    words = POLICY["sensitive_log_words"]
    for path in source_files():
        if path.suffix not in (".kt", ".java"):
            continue
        for n, line in enumerate(path.read_text(errors="replace").splitlines(), 1):
            m = LOG_CALL.search(line)
            if not m:
                continue
            args = m.group(1).lower()
            # Variables interpolated into the message are what matter; plain words in fixed text are fine.
            interpolated = " ".join(re.findall(r"\$\{?([\w.]+)", args)) + " " + re.sub(r'"[^"]*"', " ", args)
            for word in words:
                if word in interpolated:
                    check.problems.append(f"{path.relative_to(ROOT)}:{n} may log a secret (`{word}`)")
    return check


def check_backup_rules() -> Check:
    check = Check("backup", "Android cloud backup and device transfer are disabled; data leaves the phone only through user export")
    rules = ROOT / "app/src/main/res/xml/data_extraction_rules.xml"
    if not rules.exists():
        check.problems.append("data_extraction_rules.xml is missing")
        return check
    text = rules.read_text()
    for section in ("cloud-backup", "device-transfer"):
        if f"<{section}>" not in text:
            check.problems.append(f"<{section}> exclusions missing")
    src = (ROOT / "app/src/main/AndroidManifest.xml").read_text()
    if 'android:allowBackup="false"' not in src:
        check.problems.append('android:allowBackup="false" missing from AndroidManifest.xml')
    return check


def write_checklist(checks: list[Check], out: Path) -> None:
    lines = ["# Release privacy checklist", ""]
    lines.append("Generated by `scripts/verify_privacy.py`. Every box must be ticked before a release is published.")
    lines.append("")
    for c in checks:
        box = "x" if c.ok else " "
        lines.append(f"- [{box}] {c.title}")
        for p in c.problems:
            lines.append(f"  - ❌ {p}")
        for note in c.notes:
            lines.append(f"  - {note}")
    lines += [
        "",
        "Manual items (confirm in the release pull request):",
        "",
        "- [ ] THIRD_PARTY_LICENSES.md lists every runtime dependency",
        "- [ ] README permission table matches the merged manifest",
        "- [ ] Release APK was reproduced from the tagged source (see docs/BUILDING.md)",
    ]
    out.write_text("\n".join(lines) + "\n")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--deps-report", action="append", default=[], type=Path)
    parser.add_argument("--manifest")
    parser.add_argument("--checklist", type=Path)
    args = parser.parse_args()

    checks = [
        check_dependencies(args.deps_report),
        check_permissions(args.manifest),
        check_destinations(),
        check_logging(),
        check_backup_rules(),
    ]
    for c in checks:
        status = "PASS" if c.ok else "FAIL"
        print(f"[{status}] {c.title}")
        for p in c.problems:
            print(f"    - {p}")
        for n in c.notes:
            print(f"    . {n}")
    if args.checklist:
        write_checklist(checks, args.checklist)
    return 0 if all(c.ok for c in checks) else 1


if __name__ == "__main__":
    sys.exit(main())
