package com.hatkid.mkxpz.fs;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** {@link FsEntry} backed by java.io.File (app storage, shared storage). */
public class LocalEntry extends FsEntry
{
    public final File file;
    private final File root;

    public LocalEntry(File file, File root)
    {
        this.file = file;
        this.root = root;
    }

    public File getRoot()
    {
        return root;
    }

    @Override public String getName() { return file.getName(); }
    @Override public boolean isDirectory() { return file.isDirectory(); }
    @Override public long length() { return file.length(); }
    @Override public long lastModified() { return file.lastModified(); }
    @Override public boolean exists() { return file.exists(); }

    @Override
    public String key()
    {
        return "file:" + file.getAbsolutePath();
    }

    @Override
    public List<FsEntry> list() throws IOException
    {
        File[] files = file.listFiles();
        if (files == null)
            throw new IOException("Cannot read " + file);
        List<FsEntry> out = new ArrayList<>(files.length);
        for (File f : files)
            out.add(new LocalEntry(f, root));
        return out;
    }

    @Override
    public FsEntry child(String name)
    {
        File f = new File(file, name);
        return f.exists() ? new LocalEntry(f, root) : null;
    }

    @Override
    public FsEntry parent()
    {
        if (root != null && file.getAbsolutePath().equals(root.getAbsolutePath()))
            return null;
        File p = file.getParentFile();
        return p == null ? null : new LocalEntry(p, root);
    }

    @Override
    public InputStream openInput() throws IOException
    {
        return new FileInputStream(file);
    }

    @Override
    public OutputStream openOutput() throws IOException
    {
        return new FileOutputStream(file);
    }

    @Override
    public FsEntry createFile(String name, String mime) throws IOException
    {
        File f = new File(file, name);
        if (!f.exists() && !f.createNewFile())
            throw new IOException("Cannot create " + f);
        return new LocalEntry(f, root);
    }

    @Override
    public FsEntry mkdir(String name) throws IOException
    {
        File f = new File(file, name);
        if (!f.isDirectory() && !f.mkdirs())
            throw new IOException("Cannot create folder " + f);
        return new LocalEntry(f, root);
    }

    @Override
    public boolean delete()
    {
        return deleteRecursive(file);
    }

    public static boolean deleteRecursive(File f)
    {
        if (f.isDirectory() && !isSymlink(f)) {
            File[] children = f.listFiles();
            if (children != null)
                for (File c : children)
                    deleteRecursive(c);
        }
        return f.delete() || !f.exists();
    }

    private static boolean isSymlink(File f)
    {
        try {
            File canon = f.getParentFile() == null ? f
                : new File(f.getParentFile().getCanonicalFile(), f.getName());
            return !canon.getCanonicalFile().equals(canon.getAbsoluteFile());
        } catch (IOException e) {
            return false;
        }
    }

    @Override
    public FsEntry rename(String newName) throws IOException
    {
        File target = new File(file.getParentFile(), newName);
        if (target.exists())
            throw new IOException(newName + " already exists");
        if (!file.renameTo(target))
            throw new IOException("Cannot rename " + file.getName());
        return new LocalEntry(target, root);
    }

    @Override
    public FsEntry moveTo(FsEntry targetDir, String name)
    {
        if (!(targetDir instanceof LocalEntry))
            return null;
        File target = new File(((LocalEntry) targetDir).file, name);
        if (target.exists())
            return null;
        // renameTo only works on the same mount point; callers fall back to copy+delete
        return file.renameTo(target) ? new LocalEntry(target, ((LocalEntry) targetDir).root) : null;
    }

    @Override
    public boolean sameStore(FsEntry other)
    {
        return other instanceof LocalEntry;
    }
}
