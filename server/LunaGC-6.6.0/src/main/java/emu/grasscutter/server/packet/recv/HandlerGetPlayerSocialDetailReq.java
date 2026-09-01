package emu.grasscutter.server.packet.recv;

import com.google.protobuf.CodedInputStream;
import com.google.protobuf.WireFormat;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.SocialDetailOuterClass.SocialDetail;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketGetPlayerSocialDetailRsp;

@Opcodes(PacketOpcodes.GetPlayerSocialDetailReq)
public class HandlerGetPlayerSocialDetailReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        // REL4.8 raw layout: uid=11, bool flag=14. The 6.6 generated request has
        // different field numbers and previously decoded uid as zero, so the
        // response contained only an error and the edit-profile entry stayed shut.
        int uid = readUid(payload);

        SocialDetail.Builder detail = session.getServer().getSocialDetailByUid(uid);

        if (detail != null) {
            detail.setIsFriend(session.getPlayer().getFriendsList().isFriendsWith(uid));
        }

        session.send(new PacketGetPlayerSocialDetailRsp(detail));
    }

    private static int readUid(byte[] payload) throws Exception {
        CodedInputStream input = CodedInputStream.newInstance(payload);

        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) {
                break;
            }

            if (WireFormat.getTagFieldNumber(tag) == 11
                    && WireFormat.getTagWireType(tag) == WireFormat.WIRETYPE_VARINT) {
                return input.readUInt32();
            }

            if (!input.skipField(tag)) {
                break;
            }
        }

        return 0;
    }
}
