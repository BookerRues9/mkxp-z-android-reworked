package com.hatkid.mkxpz.fs;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public final class ZipUtil
{
    private ZipUtil() {}

    public interface Listener
    {
        void onEntry(String name, long bytesDone);
        boolean isCancelled();
    }

    /**
     * Extracts a ZIP stream into {@code destDir}. When every entry lives in
     * one top level folder, that folder is stripped (so "OneShot.zip" with
     * "OneShot/Data/..." extracts straight into destDir).
     */
    public static void extract(InputStreamFactory source, File destDir, Listener l) throws IOException
    {
        String prefix = commonTopFolder(source);
        String destCanon = destDir.getCanonicalPath() + File.separator;
        long done = 0;

        try (ZipInputStream zin = new ZipInputStream(new BufferedInputStream(source.open(), 256 * 1024))) {
            ZipEntry ze;
            byte[] buf = new byte[256 * 1024];
            while ((ze = zin.getNextEntry()) != null) {
                if (l != null && l.isCancelled())
                    throw new FileOps.CancelledException();

                String name = ze.getName().replace('\\', '/');
                if (prefix != null && name.startsWith(prefix))
                    name = name.substring(prefix.length());
                if (name.isEmpty() || name.startsWith("__MACOSX/"))
                    continue;

                File out = new File(destDir, name);
                // Zip-slip protection
                String canon = out.getCanonicalPath();
                if (!canon.startsWith(destCanon) && !canon.equals(destDir.getCanonicalPath()))
                    throw new IOException("Bad ZIP entry: " + ze.getName());

                if (ze.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    out.mkdirs();
                    continue;
                }
                File parent = out.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs())
                    throw new IOException("Cannot create " + parent);

                try (OutputStream os = new FileOutputStream(out)) {
                    int r;
                    while ((r = zin.read(buf)) > 0) {
                        os.write(buf, 0, r);
                        done += r;
                    }
                }
                if (ze.getTime() > 0)
                    //noinspection ResultOfMethodCallIgnored
                    out.setLastModified(ze.getTime());
                if (l != null)
                    l.onEntry(name, done);
            }
        }
    }

    public interface InputStreamFactory
    {
        InputStream open() throws IOException;
    }

    private static String commonTopFolder(InputStreamFactory source)
    {
        String top = null;
        try (ZipInputStream zin = new ZipInputStream(new BufferedInputStream(source.open()))) {
            ZipEntry ze;
            while ((ze = zin.getNextEntry()) != null) {
                String n = ze.getName().replace('\\', '/');
                if (n.startsWith("__MACOSX/"))
                    continue;
                int slash = n.indexOf('/');
                if (slash < 0)
                    return null; // a file at the root
                String t = n.substring(0, slash + 1);
                if (top == null)
                    top = t;
                else if (!top.equals(t))
                    return null;
            }
        } catch (IOException e) {
            return null;
        }
        return top;
    }

    /** Compresses {@code sources} into a ZIP written to {@code out}. */
    public static void compress(java.util.List<FsEntry> sources, OutputStream out, Listener l) throws IOException
    {
        try (ZipOutputStream zout = new ZipOutputStream(out)) {
            byte[] buf = new byte[256 * 1024];
            long[] done = {0};
            for (FsEntry e : sources)
                add(zout, e, "", buf, done, l);
        }
    }

    private static void add(ZipOutputStream zout, FsEntry e, String path, byte[] buf, long[] done, Listener l)
        throws IOException
    {
        if (l != null && l.isCancelled())
            throw new FileOps.CancelledException();
        String name = path + e.getName();
        if (e.isDirectory()) {
            zout.putNextEntry(new ZipEntry(name + "/"));
            zout.closeEntry();
            for (FsEntry c : e.list())
                add(zout, c, name + "/", buf, done, l);
            return;
        }
        ZipEntry ze = new ZipEntry(name);
        if (e.lastModified() > 0)
            ze.setTime(e.lastModified());
        zout.putNextEntry(ze);
        try (InputStream in = e.openInput()) {
            int r;
            while ((r = in.read(buf)) > 0) {
                zout.write(buf, 0, r);
                done[0] += r;
            }
        }
        zout.closeEntry();
        if (l != null)
            l.onEntry(name, done[0]);
    }
}
