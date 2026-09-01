package emu.grasscutter.utils;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** Verified 4.8 GetPlayerTokenRsp wire fields. */
public final class Proto48Rsp {
    private Proto48Rsp() {}

    private static final int SERVER_RAND_KEY = 1019;
    private static final int SIGN = 277;
    private static final int UID = 10;

    public static byte[] build(String serverRandKey, String sign, int uid) {
        var output = new ByteArrayOutputStream();
        writeString(output, SERVER_RAND_KEY, serverRandKey);
        writeString(output, SIGN, sign);
        if (uid > 0) writeUInt32(output, UID, uid);
        return output.toByteArray();
    }

    private static void writeString(ByteArrayOutputStream output, int field, String value) {
        writeVarint(output, ((long) field << 3) | 2);
        var bytes = value.getBytes(StandardCharsets.UTF_8);
        writeVarint(output, bytes.length);
        output.writeBytes(bytes);
    }

    private static void writeUInt32(ByteArrayOutputStream output, int field, int value) {
        writeVarint(output, (long) field << 3);
        writeVarint(output, Integer.toUnsignedLong(value));
    }

    private static void writeVarint(ByteArrayOutputStream output, long value) {
        while ((value & ~0x7fL) != 0) {
            output.write((int) ((value & 0x7f) | 0x80));
            value >>>= 7;
        }
        output.write((int) value);
    }
}
