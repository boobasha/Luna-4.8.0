package emu.grasscutter.server.packet.recv;

import com.google.protobuf.CodedInputStream;
import com.google.protobuf.WireFormat;
import emu.grasscutter.Grasscutter;
import emu.grasscutter.net.packet.Opcodes;
import emu.grasscutter.net.packet.PacketHandler;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketSetPlayerSignatureRsp;

@Opcodes(PacketOpcodes.SetPlayerSignatureReq)
public class HandlerSetPlayerSignatureReq extends PacketHandler {
    // REL4.8 实机抓包与原生 Obfuscated.proto OGELEPCJBGK 共同确认：
    // SetPlayerSignatureReq 的 CmdId 为 3467，签名字符串为 field 15。
    private static final int[] SIGNATURE_FIELDS = {15};

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        String signature = readString(payload, SIGNATURE_FIELDS);

        session.getPlayer().setSignature(signature);
        session.getPlayer().save();
        session.send(new PacketSetPlayerSignatureRsp(session.getPlayer()));

        Grasscutter.getLogger().info(
                "[4.8] SetPlayerSignatureReq(3467) field15 received ({} UTF-8 chars); "
                        + "saved UID {} and sent SetPlayerSignatureRsp(7425)",
                signature.codePointCount(0, signature.length()),
                session.getPlayer().getUid());
    }

    private static String readString(byte[] payload, int... fields) throws Exception {
        CodedInputStream input = CodedInputStream.newInstance(payload);

        while (!input.isAtEnd()) {
            int tag = input.readTag();

            if (tag == 0) {
                break;
            }

            int fieldNumber = WireFormat.getTagFieldNumber(tag);
            int wireType = WireFormat.getTagWireType(tag);

            if (contains(fields, fieldNumber)
                    && wireType == WireFormat.WIRETYPE_LENGTH_DELIMITED) {
                return input.readStringRequireUtf8();
            }

            if (!input.skipField(tag)) {
                break;
            }
        }

        return "";
    }

    private static boolean contains(int[] values, int value) {
        for (int v : values) {
            if (v == value) {
                return true;
            }
        }

        return false;
    }
}
