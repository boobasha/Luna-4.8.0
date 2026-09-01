package emu.grasscutter.server.packet.recv;

import com.google.protobuf.CodedInputStream;
import com.google.protobuf.WireFormat;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.MapMarkPointOuterClass.MapMarkPoint;
import emu.grasscutter.net.proto.MarkMapReqOuterClass.MarkMapReq;
import emu.grasscutter.server.game.GameSession;

@Opcodes(PacketOpcodes.MarkMapReq)
public class HandlerMarkMapReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        session.getPlayer().getMapMarksManager().handleMapMarkReq(parseNative48(payload));
    }

    /**
     * Decodes the native 4.8 MarkMapReq wire layout.
     *
     * <p>4.8 uses op=4, old=6 and mark=12. MapMarkPoint itself stayed wire-compatible, so its
     * embedded payload can be parsed by the generated semantic class.
     */
    private static MarkMapReq parseNative48(byte[] payload) throws Exception {
        var input = CodedInputStream.newInstance(payload);
        var request = MarkMapReq.newBuilder();

        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) {
                break;
            }

            int field = WireFormat.getTagFieldNumber(tag);
            int wireType = WireFormat.getTagWireType(tag);
            if (field == 4 && wireType == WireFormat.WIRETYPE_VARINT) {
                request.setOpValue(input.readEnum());
            } else if (field == 6 && wireType == WireFormat.WIRETYPE_LENGTH_DELIMITED) {
                request.setOld(MapMarkPoint.parseFrom(input.readByteArray()));
            } else if (field == 12 && wireType == WireFormat.WIRETYPE_LENGTH_DELIMITED) {
                request.setMark(MapMarkPoint.parseFrom(input.readByteArray()));
            } else {
                input.skipField(tag);
            }
        }

        return request.build();
    }
}
