"""Collect local GeoLab package identity and bounded launch/crash evidence.

Reads only GeoLab-named JARs in mods, logs/latest.log and the newest crash
report. Does not open worlds, launch Minecraft, deploy, or send the report.
"""
import argparse
from datetime import datetime, timezone
import hashlib
import json
import os
from pathlib import Path
import re
import tomllib
import zipfile


DEFAULT_EXCERPT_BYTES = 64 * 1024
MAX_METADATA_BYTES = 64 * 1024
MAX_METADATA_JAR_BYTES = 128 * 1024 * 1024


def _utc(timestamp):
    return datetime.fromtimestamp(timestamp, timezone.utc).isoformat()


def _signature(stat):
    return stat.st_dev, stat.st_ino, stat.st_size, stat.st_mtime_ns


def _hash(stream, length):
    digest = hashlib.sha256()
    remaining = length
    while remaining:
        block = stream.read(min(1024 * 1024, remaining))
        if not block:
            break
        digest.update(block)
        remaining -= len(block)
    return digest.hexdigest().upper(), length - remaining


def _redact(text):
    # Bounded excerpts can contain launcher command lines. Never retain the
    # common token/password argument forms; no credentials are sought out.
    return re.sub(
        r'(?i)((?:--)?(?:access[_-]?token|refresh[_-]?token|password)\s*(?:=|:|\s)\s*)'
        r'(?:"[^"\r\n]*"|\S+)', r'\1[REDACTED]',
        re.sub(r'(?i)(authorization\s*[:=]\s*bearer\s+)\S+', r'\1[REDACTED]', text))


def _observe(path, excerpt_bytes=None, crash=False):
    """Hash an initial-size snapshot and retain bounded, useful text only."""
    result = {"file": path.name}
    try:
        with path.open("rb") as stream:
            before = os.fstat(stream.fileno())
            result.update(bytes=before.st_size, modified_utc=_utc(before.st_mtime),
                          modified_ns=before.st_mtime_ns)
            result["sha256"], read = _hash(stream, before.st_size)
            if excerpt_bytes is not None:
                # Crash headers identify the exception and game; the tail
                # preserves final stack/context. Latest logs need their tail.
                head_size = min(8192, excerpt_bytes // 4) if crash else 0
                head_size = min(head_size, before.st_size)
                tail_size = min(excerpt_bytes - head_size, before.st_size - head_size)
                stream.seek(0)
                head = stream.read(head_size)
                stream.seek(before.st_size - tail_size)
                tail = stream.read(tail_size)
                result.update(excerpt_head=_redact(head.decode("utf-8", errors="replace")),
                              excerpt_tail=_redact(tail.decode("utf-8", errors="replace")),
                              excerpt_source_bytes=len(head) + len(tail),
                              truncated=before.st_size > len(head) + len(tail))
            else:
                result["metadata"] = _metadata(stream, before.st_size)
            result["stable_during_collection"] = (
                read == before.st_size and _signature(before) == _signature(path.stat()))
    except OSError as failure:
        result["error"] = type(failure).__name__
        result["stable_during_collection"] = False
    return result


def _metadata(stream, size):
    if size > MAX_METADATA_JAR_BYTES:
        return {"status": "jar_size_limit"}
    try:
        stream.seek(0)
        with zipfile.ZipFile(stream) as archive:
            name = "META-INF/neoforge.mods.toml"
            entries = [entry for entry in archive.infolist() if entry.filename == name]
            if len(entries) != 1:
                return {"status": "missing_or_duplicate_metadata"}
            if entries[0].file_size > MAX_METADATA_BYTES:
                return {"status": "metadata_size_limit"}
            with archive.open(entries[0]) as metadata:
                raw = metadata.read(MAX_METADATA_BYTES + 1)
            if len(raw) > MAX_METADATA_BYTES:
                return {"status": "metadata_size_limit"}
            data = tomllib.loads(raw.decode("utf-8"))
            mods = data.get("mods", [])
            if not isinstance(mods, list):
                return {"status": "invalid_mod_table"}
            geolab = [mod for mod in mods if isinstance(mod, dict) and mod.get("modId") == "geolab"]
            return {"status": "parsed" if len(geolab) == 1 else "geolab_identity_missing_or_duplicate",
                    "geolab": [{key: str(mod[key])[:512] for key in ("modId", "version", "displayName")
                                if key in mod} for mod in geolab]}
    except (OSError, ValueError, zipfile.BadZipFile, UnicodeError, RuntimeError, EOFError) as failure:
        return {"status": "unreadable", "error": type(failure).__name__}


def collect(instance, excerpt_bytes=DEFAULT_EXCERPT_BYTES):
    instance = Path(instance).resolve()
    if not instance.is_dir():
        raise ValueError("Instance directory does not exist")
    if not 1024 <= excerpt_bytes <= 1024 * 1024:
        raise ValueError("Excerpt budget must be 1024..1048576 bytes per text file")
    mods = instance / "mods"
    packages = sorted((path for path in mods.iterdir()
                       if path.is_file() and path.name.lower().startswith("geolab")
                       and path.suffix.lower() == ".jar"), key=lambda path: path.name) if mods.is_dir() else []
    observed = [_observe(path) for path in packages]
    latest = instance / "logs" / "latest.log"
    log = _observe(latest, excerpt_bytes) if latest.is_file() else None
    crash_dir = instance / "crash-reports"
    crash_count = 0
    newest = None
    newest_key = None
    if crash_dir.is_dir():
        for path in crash_dir.iterdir():
            if path.is_file() and path.suffix.lower() == ".txt":
                crash_count += 1
                key = (path.stat().st_mtime_ns, path.name)
                if newest_key is None or key > newest_key:
                    newest_key, newest = key, path
    crash = _observe(newest, excerpt_bytes, crash=True) if newest else None
    package_mtime = max((item.get("modified_ns", 0) for item in observed), default=0)
    for item in (log, crash):
        if item is not None:
            item["predates_current_package_files"] = (
                item.get("modified_ns", 0) < package_mtime if package_mtime else None)
            item.pop("modified_ns", None)
    for item in observed:
        item.pop("modified_ns", None)
    return {
        "schema": "geolab-v5-local-runtime-evidence-v1",
        "collected_utc": datetime.now(timezone.utc).isoformat(),
        "instance": str(instance),
        "scope": "local-package-and-log-evidence-only",
        "package_discovery": "GeoLab-named .jar files directly under mods; renamed jars are not identified",
        "package_identity_status": "missing" if not observed else "multiple_candidates" if len(observed) > 1
                                   else "single_candidate",
        "packages": observed,
        "latest_log": log,
        "crash_report_count": crash_count,
        "newest_crash_report": crash,
        "excerpt_budget_source_bytes_per_file": excerpt_bytes,
        "redaction": "common token/password arguments and Authorization Bearer values only",
        "same_launch_package_verified": False,
        "crash_cause_verified": False,
        "fix_verified": False,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--instance", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--excerpt-bytes", type=int, default=DEFAULT_EXCERPT_BYTES)
    args = parser.parse_args()
    # The collector must never overwrite the instance's inputs.
    if args.output.resolve().is_relative_to(args.instance.resolve()):
        parser.error("Choose an output path outside the instance directory")
    try:
        report = collect(args.instance, args.excerpt_bytes)
    except (OSError, ValueError) as failure:
        parser.error(str(failure))
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("x", encoding="utf-8") as output:
        json.dump(report, output, ensure_ascii=False, indent=2)
        output.write("\n")
    print(args.output)


if __name__ == "__main__":
    main()
