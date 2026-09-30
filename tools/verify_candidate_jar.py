"""Read-only QA archive check. Never certifies runtime or unlocks a release gate."""
import argparse
import hashlib
import json
from pathlib import Path
import tomllib
import zipfile

PROFILES = {"typical_landscape", "horn_peak", "u_valley", "talus_rock_glacier", "ridge_labyrinth", "cirque_lake"}
REQUIRED = {
    "META-INF/neoforge.mods.toml", "geolab.mixins.json",
    "data/geolab/tags/worldgen/biome/static_climate.json",
    "com/geolab/worldgen/v3/ScientificTerrainV3.class",
    "com/geolab/worldgen/v3/NearestLandformSearch.class",
    "com/geolab/GeoLabCommands.class",
}


def verify(jar: Path, classes: Path, version: str) -> dict:
    if not classes.is_dir():
        raise ValueError("Compiled main-class directory missing")
    # A single immutable byte snapshot also binds the reported hash to the ZIP
    # being checked, rather than reopening a potentially replaced artifact.
    import io
    content = jar.read_bytes()
    with zipfile.ZipFile(io.BytesIO(content)) as archive:
        entries = archive.namelist()
        names = set(entries)
        if len(entries) != len(names):
            raise ValueError("Duplicate archive entries")
        broken = archive.testzip()
        if broken:
            raise ValueError("Corrupt ZIP member: " + broken)
        if REQUIRED - names:
            raise ValueError("Missing core entries: " + str(sorted(REQUIRED - names)))
        metadata = tomllib.loads(archive.read("META-INF/neoforge.mods.toml").decode("utf-8"))
        mods = metadata.get("mods", [])
        if len(mods) != 1 or mods[0].get("modId") != "geolab" or mods[0].get("version") != version:
            raise ValueError("Unexpected mod identity/version")
        if any(name.startswith(("net/minecraft/", "net/neoforged/")) for name in names):
            raise ValueError("Bundled game/loader classes")
        if any(name.startswith("com/geolab/qa/") or name == "geolab-tall-qa.mixins.json" for name in names):
            raise ValueError("QA-only admission bypass in product archive")
        compiled = {p.relative_to(classes).as_posix(): p for p in classes.rglob("*.class")}
        packed = {name for name in names if name.endswith(".class")}
        if not compiled or packed != compiled.keys():
            raise ValueError("Archive/compiled class sets differ")
        for name, path in compiled.items():
            if archive.read(name) != path.read_bytes():
                raise ValueError("Stale/different compiled class: " + name)
        documents = {name: json.loads(archive.read(name)) for name in names if name.endswith(".json")}
        prefix = "data/geolab/worldgen/noise_settings/v3/"
        expected = {prefix + profile + ".json" for profile in PROFILES}
        if {name for name in documents if name.startswith(prefix)} != expected:
            raise ValueError("V3 profile resource set differs")
        for name in expected:
            if documents[name]["noise_router"]["final_density"].get("generation_revision") != 3:
                raise ValueError("Wrong generation revision: " + name)
    return {
        "scope": "archive-and-current-compiled-class-consistency-only",
        "jar": str(jar.resolve()), "version": version,
        "sha256": hashlib.sha256(content).hexdigest().upper(), "bytes": len(content),
        "classes": len(compiled), "json_resources": len(documents), "profiles": sorted(PROFILES),
        "runtime_verified": False, "release_approved": False,
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", required=True, type=Path)
    parser.add_argument("--classes", required=True, type=Path)
    parser.add_argument("--version", required=True)
    args = parser.parse_args()
    print(json.dumps(verify(args.jar, args.classes, args.version), ensure_ascii=False, indent=2))
