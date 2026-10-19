"""Freeze the explicitly requested intermediate performance build, not acceptance."""
from datetime import datetime
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import zipfile

from verify_candidate_jar import verify

root = Path(__file__).resolve().parents[1]
version = "0.3.8-playtest.3"
if f"mod_version={version}" not in (root / "gradle.properties").read_text():
    raise SystemExit("This packaging scope is only reviewed for playtest.3")
jar = root / "build/libs" / f"geolab-{version}.jar"
receipt = verify(jar, root / "build/classes/java/main", version)
base = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip()
branch = subprocess.check_output(["git", "branch", "--show-current"], cwd=root, text=True).strip()
out = root.parents[1] / "dist" / f"GeoLab-{version}-performance-{base[:7]}"
if out.exists():
    raise SystemExit("Refusing to overwrite a frozen test package")
out.mkdir(parents=True)
shutil.copy2(jar, out / jar.name)
shutil.copy2(root / "docs/PLAYTEST_0.3.8_PERFORMANCE_ZH.md", out / "README-试玩说明.md")
patch = subprocess.check_output(["git", "diff", "--binary", "HEAD"], cwd=root)
(out / "local-repair.patch").write_bytes(patch)
changed = subprocess.check_output(["git", "diff", "--name-only", "HEAD"], cwd=root, text=True).splitlines()
untracked = subprocess.check_output(["git", "ls-files", "--others", "--exclude-standard"], cwd=root, text=True).splitlines()
sources = sorted(set(changed + [p for p in untracked if p.startswith(("src/", "docs/feedback/", "docs/PLAYTEST_", "tools/package-performance-"))]))
source_hashes = {}
for name in sources:
    src = root / name
    if not src.is_file():
        continue
    dest = out / "source-overrides" / name
    dest.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(src, dest)
    source_hashes[name] = hashlib.sha256(dest.read_bytes()).hexdigest()
receipt.update({
    "packaged_at": datetime.now().astimezone().isoformat(),
    "git_base_commit": base, "git_branch": branch, "local_uncommitted_repair": True,
    "source_override_sha256": source_hashes,
    "model": "v4-regional-alpine-geological-materials-1m-experiment-v2",
    "performance_scope": "exact sampling, parallel physical domains, cancellation, single-flight",
    "planning_only_seconds": {"minimum": 23.414, "maximum": 33.987},
    "cross_region_wait_ms": 33923.661,
    "client_creation_verified": False, "elytra_32_chunk_acceptance": False,
    "terrain_water_material_remediation_complete": False,
    "native_fill_enabled_by_default": False,
    "user_requested_intermediate_package": True,
})
(out / "artifact-receipt.json").write_text(json.dumps(receipt, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
hashes = {p.relative_to(out).as_posix(): hashlib.sha256(p.read_bytes()).hexdigest()
          for p in sorted(out.rglob("*")) if p.is_file()}
(out / "SHA256SUMS.txt").write_text("".join(f"{sha}  {name}\n" for name, sha in hashes.items()), encoding="utf-8")
archive = Path(str(out) + ".zip")
with zipfile.ZipFile(archive, "x", compression=zipfile.ZIP_DEFLATED) as z:
    for path in sorted(out.rglob("*")):
        if path.is_file():
            z.write(path, path.relative_to(out.parent))
with zipfile.ZipFile(archive) as z:
    if z.testzip() is not None:
        raise SystemExit("Corrupt distribution archive")
    packed = z.read(out.name + "/" + jar.name)
    if hashlib.sha256(packed).hexdigest().upper() != receipt["sha256"]:
        raise SystemExit("Distribution JAR differs")
zip_sha = hashlib.sha256(archive.read_bytes()).hexdigest()
Path(str(archive) + ".sha256").write_text(f"{zip_sha}  {archive.name}\n", encoding="utf-8")
print(json.dumps({"directory": str(out), "zip": str(archive), "jar_sha256": receipt["sha256"], "zip_sha256": zip_sha}, ensure_ascii=False))
