# Stage only the reviewed native payload, without upstream Java or manifest code.
import hashlib
import pathlib
import sys
import zipfile

aar, source, dest, commit = sys.argv[1:]
source = pathlib.Path(source)
dest = pathlib.Path(dest)
lib_dir = dest / "jniLibs" / "arm64-v8a"
assets = dest / "assets"
lib_dir.mkdir(parents=True, exist_ok=True)
assets.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(aar) as z:
    names = [n for n in z.namelist() if n.startswith("jni/arm64-v8a/") and n.endswith(".so")]
    allowed = {"jni/arm64-v8a/libltw.so", "jni/arm64-v8a/libc++_shared.so"}
    if "jni/arm64-v8a/libltw.so" not in names or not set(names) <= allowed or len(names) != len(set(names)):
        raise SystemExit("Unexpected native payload: " + repr(names))
    for name in names:
        data = z.read(name)
        if len(data) < 64 or data[:6] != b"\x7fELF\x02\x01" or data[16:20] != b"\x03\x00\xb7\x00":
            raise SystemExit("Invalid ARM64 ELF: " + name)
        (lib_dir / pathlib.PurePosixPath(name).name).write_bytes(data)
        print(name, hashlib.sha256(data).hexdigest())
(assets / "LTW-LICENSE.txt").write_bytes((source / "LICENSE").read_bytes())
(assets / "LTW-SOURCE.txt").write_text(
    "LTW Optimized; LGPL-3.0 upstream. Corresponding source and build instructions:\n"
    f"https://github.com/idk-wdym134/LTW/tree/{commit}\n"
    "This package contains the unmodified native libraries from that source build.\n"
    "To replace the library, rebuild the separate plugin with your own signing key "
    "and a matching certificate pin in the corresponding launcher source.\n",
    encoding="utf-8")
