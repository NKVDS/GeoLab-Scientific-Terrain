"""Export project-owned sources/docs/artifacts without parent repo or machine state."""
from pathlib import Path
import hashlib
import json
import re
import shutil
import zipfile

root = Path(__file__).resolve().parents[1]
destination = root / ".github-export" / "GeoLab-Scientific-Terrain-20260930"
if destination.exists():
    raise SystemExit("Export destination already exists; never overwrite a previous snapshot")
directories = ("src", "docs", "tools", "gradle", "dist")
roots = ("README.md", ".gitignore", ".gitattributes", "build.gradle", "gradle.properties",
         "gradlew", "gradlew.bat", "settings.gradle", ".codex.patch", "tmp.patch")
files = [root / f for f in roots if (root / f).is_file()]
for directory in directories:
    for p in sorted((root / directory).rglob("*")):
        if p.is_symlink():
            raise SystemExit(f"Symlink requires manual scope review: {p.relative_to(root)}")
        if p.is_file() and not any(s in (".cache", "__pycache__", ".git") for s in p.parts):
            files.append(p)
text_suffixes = {".java", ".py", ".ps1", ".gradle", ".properties", ".toml", ".json",
                 ".md", ".txt", ".log", ".out", ".err", ".xml", ".yml", ".yaml", ".patch"}
patterns = (
    re.compile(rb"(?:ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{20,}"),
    re.compile(rb"github_pat_[A-Za-z0-9_]{30,}"),
    re.compile(rb"sk-(?:proj-|svcacct-)?[A-Za-z0-9_-]{24,}"),
    re.compile(rb"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----"),
    re.compile(rb"(?i)(?:accessToken|access_token|client_secret|api_key)\s*[=:]\s*[\"']?[A-Za-z0-9._-]{24,}"),
)
def scan(data, label):
    if any(pattern.search(data) for pattern in patterns):
        raise SystemExit(f"Potential credential found; upload blocked (value not printed): {label}")

for p in files:
    if p.name in (".env", "launcher_accounts.json", "usercache.json") or p.suffix in (".pem", ".key"):
        raise SystemExit(f"Private file in project allowlist: {p.relative_to(root)}")
    if p.stat().st_size >= 100_000_000:
        raise SystemExit(f"File exceeds ordinary GitHub upload limit: {p.relative_to(root)}")
    if p.suffix.lower() in text_suffixes or p.name in ("gradlew", "gradlew.bat", ".gitignore", ".gitattributes"):
        scan(p.read_bytes(), str(p.relative_to(root)))
    elif p.suffix.lower() in (".zip", ".jar"):
        with zipfile.ZipFile(p) as z:
            for entry in z.infolist():
                if Path(entry.filename).suffix.lower() in text_suffixes:
                    scan(z.read(entry), f"{p.relative_to(root)}::{entry.filename}")

destination.mkdir(parents=True)
manifest = []
for p in files:
    rel = p.relative_to(root)
    target = destination / rel
    target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(p, target)
    digest = hashlib.sha256(p.read_bytes()).hexdigest()
    if hashlib.sha256(target.read_bytes()).hexdigest() != digest:
        raise SystemExit(f"Export copy hash mismatch: {rel}")
    manifest.append({"path": rel.as_posix(), "bytes": p.stat().st_size, "sha256": digest})
record = {
    "date": "2026-09-30", "repository": "NKVDS/GeoLab-Scientific-Terrain", "visibility": "private",
    "included_directories": directories, "root_files": roots,
    "excluded": ["parent Git repository/history/unrelated projects", "Gradle/dependency caches", "build outputs except dist packages",
                 "run directories and all Minecraft saves/accounts", "raw runtime logs", "net and tmp-* decompiled third-party sources", ".github-export", "credentials/private keys"],
    "credential_pattern_scan_passed": True, "note": "Pattern scan is a precaution, not a complete security audit",
    "files": manifest, "file_count": len(manifest), "total_bytes": sum(f["bytes"] for f in manifest),
}
(destination / "UPLOAD_MANIFEST.json").write_text(json.dumps(record, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print(json.dumps({"destination": str(destination), "file_count": record["file_count"], "total_bytes": record["total_bytes"],
                  "copy_hashes_verified": True, "credential_pattern_scan_passed": True}, ensure_ascii=False))
