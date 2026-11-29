#!/usr/bin/env python3
"""Packs a folder into an Ubuntu Touch .click (no `click` tool needed).

A click is an ar archive: debian-binary, _click-binary,
control.tar.gz (control, manifest, md5sums, preinst), data.tar.gz.
usage: make_click.py <folder with manifest.json> <out dir>
"""
import hashlib, io, json, os, sys, tarfile, time

src, outdir = sys.argv[1], sys.argv[2]
man = json.load(open(os.path.join(src, "manifest.json")))
name = f"{man['name']}_{man['version']}_{man['architecture']}.click"

def tar_gz(add):
    buf = io.BytesIO()
    with tarfile.open(fileobj=buf, mode="w:gz", format=tarfile.GNU_FORMAT) as t:
        add(t)
    return buf.getvalue()

def owner(ti):
    ti.uid = ti.gid = 0
    ti.uname = ti.gname = "root"
    return ti

md5 = []
size = 0
for root, dirs, files in os.walk(src):
    dirs.sort()
    for f in sorted(files):
        p = os.path.join(root, f)
        if os.path.islink(p):
            continue
        rel = os.path.relpath(p, src)
        md5.append(f"{hashlib.md5(open(p, 'rb').read()).hexdigest()}  {rel}\n")
        size += os.path.getsize(p)

data = tar_gz(lambda t: t.add(src, arcname=".", filter=owner))

control = (f"Package: {man['name']}\nVersion: {man['version']}\nClick-Version: 0.4\n"
           f"Architecture: {man['architecture']}\nMaintainer: {man.get('maintainer', '')}\n"
           f"Installed-Size: {size // 1024}\nDescription: {man.get('title', '')}\n")
preinst = ("#! /bin/sh\necho \"Click packages may not be installed directly using dpkg.\"\n"
           "echo \"Use 'click install' instead.\"\nexit 1\n")
mani = dict(man)
mani["installed-size"] = str(size // 1024)

def add_ctl(t):
    for n, body, mode in (("control", control, 0o644), ("manifest", json.dumps(mani, indent=4) + "\n", 0o644),
                          ("md5sums", "".join(md5), 0o644), ("preinst", preinst, 0o755)):
        b = body.encode()
        ti = owner(tarfile.TarInfo("./" + n))
        ti.size, ti.mode, ti.mtime = len(b), mode, int(time.time())
        t.addfile(ti, io.BytesIO(b))
ctl = tar_gz(add_ctl)

def ar_member(n, b):
    h = ("%-16s%-12u0     0     100644  %-10d`\n" % (n, int(time.time()), len(b))).encode()
    assert len(h) == 60
    return h + b + (b"\n" if len(b) % 2 else b"")

os.makedirs(outdir, exist_ok=True)
with open(os.path.join(outdir, name), "wb") as o:
    o.write(b"!<arch>\n")
    o.write(ar_member("debian-binary", b"2.0\n"))
    o.write(ar_member("_click-binary", b"0.4\n"))
    o.write(ar_member("control.tar.gz", ctl))
    o.write(ar_member("data.tar.gz", data))
print(os.path.join(outdir, name))
