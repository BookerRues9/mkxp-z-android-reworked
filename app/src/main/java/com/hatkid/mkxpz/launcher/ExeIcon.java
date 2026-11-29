package com.hatkid.mkxpz.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Extracts the main icon of a Windows .exe (PE resources RT_GROUP_ICON / RT_ICON). */
public final class ExeIcon
{
    private ExeIcon() {}

    private static final String[] SKIP = {"steamshim", "unins", "setup", "dxsetup", "vcredist", "crash", "update",
        "config", "launcher_helper", "_______"};

    /** Picks the game's exe in a folder: Game.exe first, then the biggest plausible one. */
    public static List<File> candidates(File dir, String title)
    {
        File[] all = dir.listFiles();
        List<File> out = new ArrayList<>();
        if (all == null) return out;
        final String t = title == null ? "" : title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        List<File> exes = new ArrayList<>();
        for (File f : all) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (!f.isFile() || !n.endsWith(".exe")) continue;
            boolean skip = false;
            for (String s : SKIP) skip |= n.startsWith(s);
            if (!skip) exes.add(f);
        }
        exes.sort(new Comparator<File>() {
            int rank(File f) {
                String n = f.getName().toLowerCase(Locale.ROOT);
                if (n.equals("game.exe")) return 0;
                String b = n.substring(0, n.length() - 4).replaceAll("[^a-z0-9]", "");
                if (!t.isEmpty() && (t.contains(b) || b.contains(t))) return 1;
                return 2;
            }
            @Override public int compare(File a, File b) {
                int r = Integer.compare(rank(a), rank(b));
                return r != 0 ? r : Long.compare(b.length(), a.length());
            }
        });
        out.addAll(exes);
        return out;
    }

    public static Bitmap extract(File exe)
    {
        try (RandomAccessFile r = new RandomAccessFile(exe, "r")) {
            Pe pe = new Pe(r);
            if (pe.rsrcRva == 0) return null;
            byte[] group = pe.findFirst(14);
            if (group == null || group.length < 6) return null;
            int count = u16(group, 4);
            int best = -1, bestScore = -1, bestId = 0, bestW = 0, bestH = 0, bestBpp = 0;
            for (int i = 0; i < count && 6 + i * 14 + 14 <= group.length; i++) {
                int o = 6 + i * 14;
                int w = group[o] & 0xff, h = group[o + 1] & 0xff;
                if (w == 0) w = 256;
                if (h == 0) h = 256;
                int bpp = u16(group, o + 6);
                int id = u16(group, o + 12);
                // prefer the largest up to 256, then the most colours
                int score = Math.min(w, 256) * 64 + bpp;
                if (score > bestScore) { bestScore = score; best = i; bestId = id; bestW = w; bestH = h; bestBpp = bpp; }
            }
            if (best < 0) return null;
            byte[] img = pe.find(3, bestId);
            if (img == null) return null;
            return decodeIconImage(img, bestW, bestH, bestBpp);
        } catch (Exception e) {
            return null;
        }
    }

    static Bitmap decodeIconImage(byte[] img, int w, int h, int bpp)
    {
        // PNG-compressed entry (256x256 icons)
        if (img.length > 8 && (img[0] & 0xff) == 0x89 && img[1] == 'P' && img[2] == 'N' && img[3] == 'G')
            return BitmapFactory.decodeByteArray(img, 0, img.length);
        Bitmap b = decodeDib(img);
        if (b != null) return b;
        // let the platform try it as a one-image .ico
        byte[] ico = new byte[22 + img.length];
        ico[2] = 1; ico[4] = 1;
        ico[6] = (byte) (w >= 256 ? 0 : w); ico[7] = (byte) (h >= 256 ? 0 : h);
        ico[10] = 1; ico[12] = (byte) bpp;
        put32(ico, 14, img.length); put32(ico, 18, 22);
        System.arraycopy(img, 0, ico, 22, img.length);
        return BitmapFactory.decodeByteArray(ico, 0, ico.length);
    }

    /** BITMAPINFOHEADER icon image: XOR bitmap (1/4/8/24/32 bpp) + AND mask. */
    static Bitmap decodeDib(byte[] d)
    {
        if (d.length < 40 || u32(d, 0) < 40) return null;
        int hs = u32(d, 0);
        int w = u32(d, 4);
        int h = u32(d, 8) / 2; // XOR + AND
        int bpp = u16(d, 14);
        if (w <= 0 || h <= 0 || w > 512 || h > 512) return null;
        int colors = u32(d, 32);
        if (colors == 0 && bpp <= 8) colors = 1 << bpp;
        int pal = hs;
        int xor = pal + (bpp <= 8 ? colors * 4 : 0);
        int stride = ((w * bpp + 31) / 32) * 4;
        int andStride = ((w + 31) / 32) * 4;
        int and = xor + stride * h;
        if (and > d.length) return null;
        boolean hasAnd = and + andStride * h <= d.length;
        int[] px = new int[w * h];
        boolean anyAlpha = false;
        for (int y = 0; y < h; y++) {
            int row = xor + (h - 1 - y) * stride;
            for (int x = 0; x < w; x++) {
                int c;
                switch (bpp) {
                    case 32: {
                        int o = row + x * 4;
                        c = (d[o + 3] & 0xff) << 24 | (d[o + 2] & 0xff) << 16 | (d[o + 1] & 0xff) << 8 | (d[o] & 0xff);
                        if ((c >>> 24) != 0) anyAlpha = true;
                        break;
                    }
                    case 24: {
                        int o = row + x * 3;
                        c = 0xff000000 | (d[o + 2] & 0xff) << 16 | (d[o + 1] & 0xff) << 8 | (d[o] & 0xff);
                        break;
                    }
                    case 8: c = palette(d, pal, d[row + x] & 0xff); break;
                    case 4: c = palette(d, pal, (d[row + x / 2] >> ((x & 1) == 0 ? 4 : 0)) & 0xf); break;
                    case 1: c = palette(d, pal, (d[row + x / 8] >> (7 - (x & 7))) & 1); break;
                    default: return null;
                }
                px[y * w + x] = c;
            }
        }
        if (hasAnd && !(bpp == 32 && anyAlpha)) {
            for (int y = 0; y < h; y++) {
                int row = and + (h - 1 - y) * andStride;
                for (int x = 0; x < w; x++) {
                    boolean transparent = ((d[row + x / 8] >> (7 - (x & 7))) & 1) != 0;
                    px[y * w + x] = transparent ? 0 : (px[y * w + x] | 0xff000000);
                }
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
    }

    private static int palette(byte[] d, int pal, int i)
    {
        int o = pal + i * 4;
        if (o + 3 >= d.length) return 0xff000000;
        return 0xff000000 | (d[o + 2] & 0xff) << 16 | (d[o + 1] & 0xff) << 8 | (d[o] & 0xff);
    }

    static int u16(byte[] b, int o) { return (b[o] & 0xff) | (b[o + 1] & 0xff) << 8; }
    static int u32(byte[] b, int o) { return u16(b, o) | u16(b, o + 2) << 16; }
    static void put32(byte[] b, int o, int v) { b[o] = (byte) v; b[o + 1] = (byte) (v >> 8); b[o + 2] = (byte) (v >> 16); b[o + 3] = (byte) (v >> 24); }

    /** Just enough of the PE format to walk the resource tree. */
    private static final class Pe
    {
        final RandomAccessFile r;
        int rsrcRva;
        int[][] sections; // {va, vsize, rawPtr, rawSize}

        Pe(RandomAccessFile r) throws IOException
        {
            this.r = r;
            byte[] dos = read(0, 64);
            if (dos[0] != 'M' || dos[1] != 'Z') throw new IOException("not an exe");
            int pe = u32(dos, 0x3c);
            byte[] h = read(pe, 24);
            if (h[0] != 'P' || h[1] != 'E') throw new IOException("no PE header");
            int nsec = u16(h, 6);
            int optSize = u16(h, 20);
            byte[] opt = read(pe + 24, optSize);
            int magic = u16(opt, 0);
            int dd = magic == 0x20b ? 112 : 96;
            if (dd + 24 <= opt.length)
                rsrcRva = u32(opt, dd + 16);
            sections = new int[nsec][];
            byte[] st = read(pe + 24 + optSize, nsec * 40);
            for (int i = 0; i < nsec; i++) {
                int o = i * 40;
                sections[i] = new int[] {u32(st, o + 12), u32(st, o + 8), u32(st, o + 20), u32(st, o + 16)};
            }
        }

        long off(int rva)
        {
            for (int[] s : sections) {
                int size = Math.max(s[1], s[3]);
                if (rva >= s[0] && rva < s[0] + size)
                    return (long) s[2] + (rva - s[0]);
            }
            return -1;
        }

        byte[] read(long off, int n) throws IOException
        {
            if (off < 0 || n < 0 || n > 8 << 20) throw new IOException("bad read");
            byte[] b = new byte[n];
            r.seek(off);
            r.readFully(b);
            return b;
        }

        /** Entries of a resource directory: {id or -1 for names, offset(with high bit)} */
        int[][] dir(int dirOff) throws IOException
        {
            long base = off(rsrcRva);
            byte[] h = read(base + dirOff, 16);
            int n = u16(h, 12) + u16(h, 14);
            if (n > 4096) throw new IOException("bad dir");
            byte[] e = read(base + dirOff + 16, n * 8);
            int[][] out = new int[n][];
            for (int i = 0; i < n; i++) {
                int name = u32(e, i * 8);
                out[i] = new int[] {name < 0 ? -1 : name, u32(e, i * 8 + 4)};
            }
            return out;
        }

        byte[] leaf(int entry) throws IOException
        {
            // descend to the first language until a data entry
            while (entry < 0) {
                int[][] d = dir(entry & 0x7fffffff);
                if (d.length == 0) return null;
                entry = d[0][1];
            }
            long base = off(rsrcRva);
            byte[] de = read(base + entry, 16);
            int rva = u32(de, 0), size = u32(de, 4);
            return read(off(rva), size);
        }

        int[] typeDir(int type) throws IOException
        {
            for (int[] e : dir(0))
                if (e[0] == type && e[1] < 0) return e;
            return null;
        }

        byte[] findFirst(int type) throws IOException
        {
            int[] t = typeDir(type);
            if (t == null) return null;
            int[][] ids = dir(t[1] & 0x7fffffff);
            if (ids.length == 0) return null;
            return leaf(ids[0][1]);
        }

        byte[] find(int type, int id) throws IOException
        {
            int[] t = typeDir(type);
            if (t == null) return null;
            for (int[] e : dir(t[1] & 0x7fffffff))
                if (e[0] == id) return leaf(e[1]);
            return null;
        }
    }
}
