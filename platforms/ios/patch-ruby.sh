#!/bin/sh
# Small source fixes so mkxp-z's Ruby 3.1 cross compiles for iOS.
# Run inside a copy of the Ruby source tree.
set -e
# K&R declarations of libc functions clash with the iOS SDK prototypes
for f in strftime.c error.c ruby.c dln_find.c dir.c dln.c ext/etc/etc.c; do
  [ -f "$f" ] || continue
  perl -0pi -e 's/^[ \t]*(extern[ \t]+)?(char|void|long)[ \t]*\*?[ \t]*(getenv|strerror|getlogin|malloc|realloc|time)\(\);[ \t]*$//mg' "$f"
done
# <sys/vnode.h> is macOS only; dir.c just needs the vtype / vtagtype values (from XNU)
perl -0pi -e 's|# include <sys/vnode.h>|# if __has_include(<sys/vnode.h>)\n#  include <sys/vnode.h>\n# else\nenum vtype { VNON, VREG, VDIR, VBLK, VCHR, VLNK, VSOCK, VFIFO, VBAD, VSTR, VCPLX };\nenum vtagtype { VT_NON, VT_UFS, VT_NFS, VT_MFS, VT_MSDOSFS, VT_LFS, VT_LOFS, VT_FDESC, VT_PORTAL, VT_NULL, VT_UMAP, VT_KERNFS, VT_PROCFS, VT_AFS, VT_ISOFS, VT_MOCKFS, VT_HFS, VT_ZFS, VT_DEVFS, VT_WEBDAV, VT_UDF, VT_AFP, VT_CDDA, VT_CIFS, VT_OTHER };\n# endif|' dir.c
# Static extensions only: no loadable bundles, so no -bundle_loader (its
# $(BUILTRUBY) is empty when cross compiling and ld rejects the flag)
for f in configure.ac configure; do
  [ -f "$f" ] && perl -pi -e "s/EXTDLDFLAGS=\"-bundle_loader '\\\\\\\$\(BUILTRUBY\)'\"/EXTDLDFLAGS=\"\"/" "$f"
done
grep -n "bundle_loader" configure.ac configure 2>/dev/null || true
