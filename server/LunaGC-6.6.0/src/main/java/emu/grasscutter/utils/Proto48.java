package emu.grasscutter.utils;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** 已确认原生 4.8 协议边界使用的最小 protobuf 线格式读取器。 */
public final class Proto48 {
    private Proto48() {}

    public static final int TOKEN_REQ_ACCOUNT_UID = 9;
    public static final int TOKEN_REQ_ACCOUNT_TOKEN = 10;
    public static final int TOKEN_REQ_KEY_ID = 43;
    public static final int TOKEN_REQ_CLIENT_RAND_KEY = 450;

    public static final class Parsed {
        public final Map<Integer, byte[]> lengthDelimited = new HashMap<>();
        public final Map<Integer, Long> varints = new HashMap<>();

        public String string(int field) {
            var value = lengthDelimited.get(field);
            return value == null ? "" : new String(value, StandardCharsets.UTF_8);
        }

        public long number(int field) {
            return varints.getOrDefault(field, 0L);
        }

        public byte[] bytes(int field) {
            return lengthDelimited.get(field);
        }
    }

    public static Parsed parse(byte[] data) {
        var result = new Parsed();
        int offset = 0;
        while (offset < data.length) {
            var tag = readVarint(data, offset);
            if (tag.size <= 0) break;
            offset += tag.size;
            int field = (int) (tag.value >>> 3);
            int wireType = (int) (tag.value & 7);
            if (field <= 0) break;
            if (wireType == 0) {
                var value = readVarint(data, offset);
                if (value.size <= 0) break;
                offset += value.size;
                result.varints.put(field, value.value);
            } else if (wireType == 1) {
                if (offset + 8 > data.length) break;
                offset += 8;
            } else if (wireType == 2) {
                var length = readVarint(data, offset);
                if (length.size <= 0 || length.value < 0 || length.value > Integer.MAX_VALUE) break;
                offset += length.size;
                int size = (int) length.value;
                if (offset + size > data.length) break;
                var value = new byte[size];
                System.arraycopy(data, offset, value, 0, size);
                offset += size;
                result.lengthDelimited.put(field, value);
            } else if (wireType == 5) {
                if (offset + 4 > data.length) break;
                offset += 4;
            } else {
                break;
            }
        }
        return result;
    }

    private static Varint readVarint(byte[] data, int offset) {
        long value = 0;
        int shift = 0;
        for (int index = offset; index < data.length && shift < 64; index++, shift += 7) {
            int current = data[index] & 0xff;
            value |= (long) (current & 0x7f) << shift;
            if ((current & 0x80) == 0) return new Varint(value, index - offset + 1);
        }
        return new Varint(0, -1);
    }

    private record Varint(long value, int size) {}
}
