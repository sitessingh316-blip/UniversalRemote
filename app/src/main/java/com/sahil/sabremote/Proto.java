package com.sahil.sabremote;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;

/** Protobuf ka utna hissa jitna Android TV protocol ko chahiye. */
final class Proto {
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    private static void varint(OutputStream o, long v) throws IOException {
        while ((v & ~0x7FL) != 0) {
            o.write((int) ((v & 0x7F) | 0x80));
            v >>>= 7;
        }
        o.write((int) v);
    }

    Proto num(int field, long value) {
        try {
            varint(out, field << 3);
            varint(out, value);
        } catch (IOException e) { throw new AssertionError(e); }
        return this;
    }

    Proto bytes(int field, byte[] value) {
        try {
            varint(out, (field << 3) | 2);
            varint(out, value.length);
            out.write(value);
        } catch (IOException e) { throw new AssertionError(e); }
        return this;
    }

    Proto str(int field, String s) { return bytes(field, s.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }

    Proto msg(int field, Proto p) { return bytes(field, p.out.toByteArray()); }

    void send(OutputStream o) throws IOException {
        ByteArrayOutputStream frame = new ByteArrayOutputStream();
        varint(frame, out.size());
        out.writeTo(frame);
        frame.writeTo(o);
        o.flush();
    }

    private static long readVarint(InputStream in) throws IOException {
        long v = 0;
        for (int shift = 0; shift < 64; shift += 7) {
            int b = in.read();
            if (b < 0) throw new EOFException("Connection closed");
            v |= (long) (b & 0x7F) << shift;
            if ((b & 0x80) == 0) return v;
        }
        throw new IOException("Invalid data");
    }

    static byte[] readFrame(InputStream in) throws IOException {
        long n = readVarint(in);
        if (n < 0 || n > 1 << 20) throw new IOException("Invalid data");
        byte[] data = new byte[(int) n];
        for (int off = 0; off < n; ) {
            int r = in.read(data, off, (int) n - off);
            if (r < 0) throw new EOFException("Connection closed");
            off += r;
        }
        return data;
    }

    /** field number -> Long ya byte[] */
    static Map<Integer, Object> parse(byte[] data) throws IOException {
        Map<Integer, Object> map = new HashMap<>();
        java.io.ByteArrayInputStream in = new java.io.ByteArrayInputStream(data);
        while (in.available() > 0) {
            long tag = readVarint(in);
            int field = (int) (tag >>> 3), wire = (int) (tag & 7);
            if (wire == 0) map.put(field, readVarint(in));
            else if (wire == 2) map.put(field, readFrame(in));
            else if (wire == 5) in.skip(4);
            else if (wire == 1) in.skip(8);
            else throw new IOException("Invalid data");
        }
        return map;
    }
}
