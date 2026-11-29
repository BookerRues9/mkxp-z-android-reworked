package com.hatkid.mkxpz.fs;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/**
 * A file or folder, either on a real file system ({@link LocalEntry}) or
 * behind the Storage Access Framework ({@link SafEntry}).
 */
public abstract class FsEntry
{
    public abstract String getName();
    public abstract boolean isDirectory();
    public abstract long length();
    public abstract long lastModified();
    public abstract boolean exists();

    /** Unique key, used to compare entries and detect "copy into itself". */
    public abstract String key();

    public abstract List<FsEntry> list() throws IOException;
    public abstract FsEntry child(String name) throws IOException;
    public abstract FsEntry parent();

    public abstract InputStream openInput() throws IOException;
    public abstract OutputStream openOutput() throws IOException;

    public abstract FsEntry createFile(String name, String mime) throws IOException;
    public abstract FsEntry mkdir(String name) throws IOException;
    public abstract boolean delete();
    public abstract FsEntry rename(String newName) throws IOException;

    /** Fast move inside the same backend, or null when not possible. */
    public FsEntry moveTo(FsEntry targetDir, String name) { return null; }

    /** Same backend (and same root) as {@code other}? */
    public abstract boolean sameStore(FsEntry other);

    public String mimeType()
    {
        return isDirectory() ? "vnd.android.document/directory" : Mime.fromName(getName());
    }

    /** Is {@code this} the same as, or inside of, {@code other}? */
    public boolean isInside(FsEntry other)
    {
        if (!sameStore(other))
            return false;
        String a = key(), b = other.key();
        return a.equals(b) || a.startsWith(b.endsWith("/") ? b : b + "/");
    }

    @Override
    public boolean equals(Object o)
    {
        return o instanceof FsEntry && ((FsEntry) o).key().equals(key());
    }

    @Override
    public int hashCode()
    {
        return key().hashCode();
    }
}
