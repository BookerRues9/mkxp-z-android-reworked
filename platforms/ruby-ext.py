#!/usr/bin/env python3
"""Collects the statically linked Ruby extensions and encodings of a Ruby
build (--with-static-linked-ext) so the engine can link them:

  ruby-extinit.o  ruby-encinit.o   register every extension / encoding
  libruby-exts.a                   the extensions (zlib, openssl, ...) and
                                   encodings (Shift_JIS, CP1252, ...)
  ruby-ext-libs.txt                system libraries they need

Without them libruby-static.a only has dummy Init_ext/Init_enc: no Zlib,
no Shift_JIS. usage: ruby-ext.py <ruby build dir> <dest lib dir>
"""
import os, re, shutil, subprocess, sys, tempfile

src, dest = sys.argv[1], sys.argv[2]
mk = open(os.path.join(src, "exts.mk")).read().replace("\\\n", " ")

def var(name):
    m = re.search(r"^%s\s*=(.*)$" % name, mk, re.M)
    return m.group(1).split() if m else []

objs = var("EXTOBJS")
archives = [o for o in objs if o.endswith(".a")]
archives += ["enc/libenc.a", "enc/libtrans.a"]
archives = [os.path.join(src, a) for a in archives if os.path.exists(os.path.join(src, a))]

os.makedirs(dest, exist_ok=True)
shutil.copy(os.path.join(src, "ext", "extinit.o"), os.path.join(dest, "ruby-extinit.o"))
shutil.copy(os.path.join(src, "enc", "encinit.o"), os.path.join(dest, "ruby-encinit.o"))

out = os.path.join(dest, "libruby-exts.a")
if os.path.exists(out):
    os.remove(out)
if sys.platform == "darwin":
    subprocess.check_call(["libtool", "-static", "-o", out] + archives)
else:
    script = "CREATE %s\n" % out + "".join("ADDLIB %s\n" % a for a in archives) + "SAVE\nEND\n"
    subprocess.run(["ar", "-M"], input=script.encode(), check=True)

libs = [l for l in var("EXTLIBS") if l.startswith("-l")]
open(os.path.join(dest, "ruby-ext-libs.txt"), "w").write(" ".join(dict.fromkeys(libs)) + "\n")
print("%d extension/encoding archives -> %s (%s)" % (len(archives), out, " ".join(libs)))
