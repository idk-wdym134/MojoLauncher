#!/usr/bin/env python3
"""Stage only verified, pinned diagnostic binaries. Never unpack arbitrary paths."""
import hashlib
import pathlib
import shutil
import struct
import sys
import tarfile
import zipfile

HOST_SHA = "222a37a3798b958157251248f178b37cb50d6d979edbbc41c6dca3b000cb4576"
CLIENT_SHA = "eeb8f59291d15a845b89ea0bcc932a91389c533cb86f72ef88384fafd54f4263"
ASSETS = "assets/virgl-diagnostic/"
JNI = "jniLibs/arm64-v8a/"
HOST = {
    "./bin/virgl_test_server": JNI + "libmjvirgl_host.so",
    "./lib/libvirglrenderer.so.1.11.0": ASSETS + "host/libvirglrenderer.so.1",
    "./lib/libepoxy.so.0": ASSETS + "host/libepoxy.so.0",
    "./VIRGL-COPYING": ASSETS + "licenses/virgl-COPYING",
    "./BUILD-NOTES.txt": ASSETS + "host-build.txt",
}
CLIENT = {
    "./bin/virpipe_smoke": JNI + "libmjvirgl_smoke.so",
    "./lib/libEGL_mesa.so": ASSETS + "client/libEGL_mesa.so",
    "./lib/libgallium_dri.so": ASSETS + "client/libgallium_dri.so",
    "./lib/libdrm.so": ASSETS + "client/libdrm.so",
    "./BUILD-NOTES.txt": ASSETS + "client-build.txt",
    "./licenses/license.rst": ASSETS + "licenses/mesa-license.rst",
    "./licenses/libdrm-README.rst": ASSETS + "licenses/libdrm-README.rst",
}
def sha(data):
    return hashlib.sha256(data).hexdigest()
def elf64_arm(data):
    if data[:6] != b"\x7fELF\x02\x01" or len(data) < 64 or struct.unpack_from("<HH", data, 16) != (3, 183):
        raise ValueError("Expected AArch64 ELF ET_DYN")
def stage(path, digest, entries, dest):
    blob = path.read_bytes()
    if sha(blob) != digest:
        raise ValueError(f"Pinned artifact SHA-256 mismatch: {path}")
    with tarfile.open(path, "r:gz") as archive:
        for member, output in entries.items():
            info = archive.getmember(member)
            if not info.isfile() or info.size <= 0 or info.size > 64 * 1024 * 1024:
                raise ValueError(f"Unexpected tar member: {member}")
            data = archive.extractfile(info).read()
            if "/lib" in output and not output.startswith(ASSETS + "licenses/"):
                elf64_arm(data)
            out = dest / output
            out.parent.mkdir(parents=True, exist_ok=True)
            out.write_bytes(data)
            print(f"Staged {output}: {len(data)} bytes")
def verify(apk):
    with zipfile.ZipFile(apk) as z:
        names = set(z.namelist())
        for output in [*HOST.values(), *CLIENT.values()]:
            name = output.replace(JNI, "lib/arm64-v8a/", 1) if output.startswith(JNI) else output
            if name not in names:
                raise ValueError(f"APK missing {name}")
            data = z.read(name)
            if "/lib" in output and not output.startswith(ASSETS + "licenses/"):
                elf64_arm(data)
        # SHA file lists exact installed executable and library bytes.
        for row in z.read(ASSETS + "SHA256SUMS").decode("ascii").splitlines():
            digest, output = row.split("  ", 1)
            name = output.replace(JNI, "lib/arm64-v8a/", 1) if output.startswith(JNI) else output
            if sha(z.read(name)) != digest:
                raise ValueError(f"APK changed pinned runtime file: {name}")
        print("APK contains all pinned diagnostic runtime files")
if __name__ == "__main__":
    if len(sys.argv) == 3 and sys.argv[1] == "--verify-apk":
        verify(pathlib.Path(sys.argv[2]))
    elif len(sys.argv) == 4:
        host, client, dest = map(pathlib.Path, sys.argv[1:])
        stage(host, HOST_SHA, HOST, dest)
        stage(client, CLIENT_SHA, CLIENT, dest)
        sums = []
        for output in [*HOST.values(), *CLIENT.values()]:
            if "/lib" in output and not output.startswith(ASSETS + "licenses/"):
                sums.append(f"{sha((dest / output).read_bytes())}  {output}")
        (dest / ASSETS / "SHA256SUMS").write_text("\n".join(sums) + "\n", encoding="ascii")
    else:
        raise SystemExit("usage: stage_diagnostic.py HOST.tar.gz CLIENT.tar.gz src/main | --verify-apk APK")
