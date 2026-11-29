package com.hatkid.mkxpz.analyzer;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

/** Reads the file list of Game.rgssad / .rgss2a / .rgss3a and extracts single files. */
public final class RgssArchive
{
    public static final class Entry
    {
        public String name;
        public long offset;
        public int size;
        public int key;
    }

    public final File file;
    public final int version;
    public final List<Entry> entries = new ArrayList<>();

    private RgssArchive(File f, int version) { file = f; this.version = version; }

    private static int u32(RandomAccessFile r) throws IOException
    {
        int a = r.read(), b = r.read(), c = r.read(), d = r.read();
        if ((a | b | c | d) < 0) throw new IOException("eof");
        return a | (b << 8) | (c << 16) | (d << 24);
    }

    public static RgssArchive open(File f) throws IOException
    {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            byte[] magic = new byte[8];
            r.readFully(magic);
            if (!new String(magic, 0, 6, "ISO-8859-1").equals("RGSSAD"))
                throw new IOException("not an RGSS archive");
            int ver = magic[7];
            RgssArchive a = new RgssArchive(f, ver);
            if (ver == 1) {
                int key = 0xDEADCAFE;
                long len = r.length();
                while (r.getFilePointer() < len) {
                    Entry e = new Entry();
                    int nl = u32(r) ^ key; key = key * 7 + 3;
                    if (nl <= 0 || nl > 4096) break;
                    byte[] nb = new byte[nl];
                    r.readFully(nb);
                    for (int i = 0; i < nl; i++) { nb[i] = (byte) (nb[i] ^ (key & 0xff)); key = key * 7 + 3; }
                    e.name = new String(nb, "UTF-8").replace('\\', '/');
                    e.size = u32(r) ^ key; key = key * 7 + 3;
                    e.offset = r.getFilePointer();
                    e.key = key;
                    a.entries.add(e);
                    r.seek(e.offset + (e.size & 0xffffffffL));
                }
            } else if (ver == 3) {
                int key = u32(r) * 9 + 3;
                while (true) {
                    Entry e = new Entry();
                    e.offset = (u32(r) ^ key) & 0xffffffffL;
                    if (e.offset == 0) break;
                    e.size = u32(r) ^ key;
                    e.key = u32(r) ^ key;
                    int nl = u32(r) ^ key;
                    if (nl <= 0 || nl > 4096) break;
                    byte[] nb = new byte[nl];
                    r.readFully(nb);
                    for (int i = 0; i < nl; i++) nb[i] = (byte) (nb[i] ^ ((key >> (8 * (i % 4))) & 0xff));
                    e.name = new String(nb, "UTF-8").replace('\\', '/');
                    a.entries.add(e);
                }
            } else {
                throw new IOException("unknown archive version " + ver);
            }
            return a;
        }
    }

    public Entry find(String name)
    {
        for (Entry e : entries)
            if (e.name.equalsIgnoreCase(name))
                return e;
        return null;
    }

    public byte[] read(Entry e) throws IOException
    {
        byte[] b = new byte[e.size];
        try (RandomAccessFile r = new RandomAccessFile(file, "r")) {
            r.seek(e.offset);
            r.readFully(b);
        }
        int key = e.key;
        for (int i = 0; i < b.length; i += 4) {
            for (int j = 0; j < 4 && i + j < b.length; j++)
                b[i + j] = (byte) (b[i + j] ^ ((key >> (8 * j)) & 0xff));
            key = key * 7 + 3;
        }
        return b;
    }
}
