package io.grasscutter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import emu.grasscutter.utils.Native48Codec;
import emu.grasscutter.utils.Native48Wire;
import com.google.protobuf.CodedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

public final class Native48ShowcaseProtocolTest {
    @Test
    public void decodesPackedAvatarShowcaseRequest() throws Exception {
        byte[] request = message(output -> {
            writeUInt(output, 8, 1);
            writePackedUInt(output, 15, List.of(10000002, 10000003));
        });

        var decoded = Native48Codec.decodeUpdatePlayerShowAvatarListRequest(request);

        assertEquals(true, decoded.showAvatar());
        assertEquals(List.of(10000002, 10000003), decoded.avatarIds());
    }

    @Test
    public void decodesUnpackedNameCardShowcaseRequest() throws Exception {
        byte[] request = message(output -> {
            writeUInt(output, 4, 210001);
            writeUInt(output, 4, 210002);
        });

        var decoded = Native48Codec.decodeUpdatePlayerShowNameCardListRequest(request);

        assertEquals(List.of(210001, 210002), decoded.nameCardIds());
    }

    @Test
    public void acceptsBothRepeatedEncodingsForEachShowcaseRequest() throws Exception {
        byte[] avatarRequest = message(output -> {
            writeUInt(output, 15, 10000002);
            writeUInt(output, 15, 10000003);
        });
        byte[] nameCardRequest = message(output ->
                writePackedUInt(output, 4, List.of(210001, 210002)));

        assertEquals(
                List.of(10000002, 10000003),
                Native48Codec.decodeUpdatePlayerShowAvatarListRequest(avatarRequest).avatarIds());
        assertEquals(
                List.of(210001, 210002),
                Native48Codec.decodeUpdatePlayerShowNameCardListRequest(nameCardRequest).nameCardIds());
    }

    @Test
    public void encodesAvatarShowcaseResponse() throws Exception {
        byte[] response = Native48Wire.updatePlayerShowAvatarListResponse(
                true, List.of(10000002, 10000003), 0);

        assertEquals(List.of(10000002, 10000003), readRepeatedUInt32(response, 6));
        assertEquals(List.of(), readRepeatedUInt32(response, 13));
        assertEquals(List.of(1), readRepeatedUInt32(response, 15));
    }

    @Test
    public void encodesNameCardShowcaseResponse() throws Exception {
        byte[] response = Native48Wire.updatePlayerShowNameCardListResponse(
                List.of(210001, 210002), 0);

        assertEquals(List.of(210001, 210002), readRepeatedUInt32(response, 10));
        assertEquals(List.of(), readRepeatedUInt32(response, 15));
    }

    private static byte[] message(Writer writer) {
        var output = new ByteArrayOutputStream();
        writer.write(output);
        return output.toByteArray();
    }

    private static void writePackedUInt(
            ByteArrayOutputStream output, int field, Iterable<Integer> values) {
        var packed = new ByteArrayOutputStream();
        values.forEach(value -> writeVarint(packed, Integer.toUnsignedLong(value)));
        writeBytes(output, field, packed.toByteArray());
    }

    private static void writeBytes(ByteArrayOutputStream output, int field, byte[] value) {
        writeVarint(output, ((long) field << 3) | 2);
        writeVarint(output, value.length);
        output.writeBytes(value);
    }

    private static void writeUInt(ByteArrayOutputStream output, int field, int value) {
        writeVarint(output, (long) field << 3);
        writeVarint(output, Integer.toUnsignedLong(value));
    }

    private static List<Integer> readRepeatedUInt32(byte[] payload, int wantedField)
            throws IOException {
        var input = CodedInputStream.newInstance(payload);
        var values = new ArrayList<Integer>();
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            int field = tag >>> 3;
            int wireType = tag & 7;
            if (field == wantedField && wireType == 0) {
                values.add(input.readUInt32());
            } else if (field == wantedField && wireType == 2) {
                int oldLimit = input.pushLimit(input.readRawVarint32());
                while (input.getBytesUntilLimit() > 0) values.add(input.readUInt32());
                input.popLimit(oldLimit);
            } else if (!input.skipField(tag)) {
                break;
            }
        }
        return List.copyOf(values);
    }

    private static void writeVarint(ByteArrayOutputStream output, long value) {
        while ((value & ~0x7fL) != 0) {
            output.write((int) ((value & 0x7f) | 0x80));
            value >>>= 7;
        }
        output.write((int) value);
    }

    @FunctionalInterface
    private interface Writer {
        void write(ByteArrayOutputStream output);
    }
}
