"""Fails unless the phone file is the full app with only the x86 libraries left out. Usage: compare_apks.py full.apk phones.apk"""
import sys, zipfile

full, phones = (zipfile.ZipFile(p) for p in sys.argv[1:3])
crc = lambda z: {i.filename: i.CRC for i in z.infolist() if not i.filename.startswith("META-INF/")}
a, b = crc(full), crc(phones)
a = {k: v for k, v in a.items() if not k.startswith(("lib/x86/", "lib/x86_64/"))}
wrong = sorted(k for k in a.keys() | b.keys() if a.get(k) != b.get(k))
libs = sorted({k.split("/")[1] for k in b if k.startswith("lib/")})
print("files:", len(b), "chips:", libs, "different:", wrong)
sys.exit(bool(wrong) or libs != ["arm64-v8a", "armeabi-v7a"])
