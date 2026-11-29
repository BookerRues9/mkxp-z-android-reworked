package com.hatkid.mkxpz.analyzer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal reader for Ruby's Marshal 4.8 format, enough for RPG Maker script
 * files (arrays of [id, name, zlib data]). Strings come back as byte[],
 * symbols as String, arrays as List, hashes as Map, objects as Map of ivars.
 */
public final class RubyMarshal
{
    private final byte[] d;
    private int p;
    private final List<String> symbols = new ArrayList<>();
    private final List<Object> objects = new ArrayList<>();

    private RubyMarshal(byte[] data) { d = data; }

    public static Object load(byte[] data) throws IOException
    {
        RubyMarshal m = new RubyMarshal(data);
        if (data.length < 2 || data[0] != 4 || data[1] != 8)
            throw new IOException("not a Marshal 4.8 stream");
        m.p = 2;
        return m.read();
    }

    private int u8() throws IOException
    {
        if (p >= d.length) throw new IOException("unexpected end");
        return d[p++] & 0xff;
    }

    private long fixnum() throws IOException
    {
        int c = (byte) u8();
        if (c == 0) return 0;
        if (c > 0 && c <= 4) {
            long v = 0;
            for (int i = 0; i < c; i++) v |= ((long) u8()) << (8 * i);
            return v;
        }
        if (c < 0 && c >= -4) {
            long v = -1;
            for (int i = 0; i < -c; i++) {
                v &= ~(0xffL << (8 * i));
                v |= ((long) u8()) << (8 * i);
            }
            return v;
        }
        return c > 0 ? c - 5 : c + 5;
    }

    private byte[] bytes() throws IOException
    {
        int n = (int) fixnum();
        if (n < 0 || p + n > d.length) throw new IOException("bad length");
        byte[] b = new byte[n];
        System.arraycopy(d, p, b, 0, n);
        p += n;
        return b;
    }

    private String symbol() throws IOException
    {
        int t = u8();
        if (t == ':') {
            String s = new String(bytes(), "UTF-8");
            symbols.add(s);
            return s;
        }
        if (t == ';') return symbols.get((int) fixnum());
        throw new IOException("symbol expected");
    }

    private Object read() throws IOException
    {
        int t = u8();
        switch (t) {
            case '0': return null;
            case 'T': return Boolean.TRUE;
            case 'F': return Boolean.FALSE;
            case 'i': return fixnum();
            case ':': { String s = new String(bytes(), "UTF-8"); symbols.add(s); return s; }
            case ';': return symbols.get((int) fixnum());
            case '@': return objects.get((int) fixnum());
            case '"': { byte[] b = bytes(); objects.add(b); return b; }
            case 'f': { String s = new String(bytes(), "UTF-8"); Object o = s; objects.add(o); return o; }
            case 'l': { u8(); int n = (int) fixnum(); p += n * 2; Object o = 0L; objects.add(o); return o; }
            case 'I': {
                Object o = read();
                int n = (int) fixnum();
                for (int i = 0; i < n; i++) { symbol(); read(); }
                return o;
            }
            case '[': {
                List<Object> l = new ArrayList<>();
                objects.add(l);
                int n = (int) fixnum();
                for (int i = 0; i < n; i++) l.add(read());
                return l;
            }
            case '{': case '}': {
                Map<Object, Object> h = new HashMap<>();
                objects.add(h);
                int n = (int) fixnum();
                for (int i = 0; i < n; i++) {
                    Object k = read();
                    h.put(k instanceof byte[] ? new String((byte[]) k, "UTF-8") : k, read());
                }
                if (t == '}') read();
                return h;
            }
            case 'o': {
                Map<Object, Object> h = new HashMap<>();
                objects.add(h);
                h.put("__class", symbol());
                int n = (int) fixnum();
                for (int i = 0; i < n; i++) h.put(symbol(), read());
                return h;
            }
            case 'u': { symbol(); byte[] b = bytes(); objects.add(b); return b; }
            case 'U': { symbol(); Object o = read(); objects.add(o); return o; }
            case 'e': { symbol(); return read(); }
            case 'c': case 'm': case 'M': { String s = new String(bytes(), "UTF-8"); objects.add(s); return s; }
            case 'S': {
                Map<Object, Object> h = new HashMap<>();
                objects.add(h);
                h.put("__class", symbol());
                int n = (int) fixnum();
                for (int i = 0; i < n; i++) h.put(symbol(), read());
                return h;
            }
            case 'C': { symbol(); return read(); }
            case '/': { byte[] b = bytes(); objects.add(b); u8(); return b; }
            default:
                throw new IOException("unsupported Marshal type '" + (char) t + "' at " + (p - 1));
        }
    }
}
