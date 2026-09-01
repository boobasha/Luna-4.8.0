package emu.grasscutter.server.packet.recv;

import com.google.protobuf.CodedInputStream;
import com.google.protobuf.WireFormat;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketSetPlayerNameRsp;

@Opcodes(PacketOpcodes.SetPlayerNameReq)
public class HandlerSetPlayerNameReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        // REL4.8 SetPlayerNameReq stores nick_name in field 12.  The generated 6.6 class uses
        // another field number and therefore returned an empty string for a valid 4.8 request.
        CodedInputStream input = CodedInputStream.newInstance(payload);
        String nickname = null;
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) {
                break;
            }

            if (WireFormat.getTagFieldNumber(tag) == 12
                    && WireFormat.getTagWireType(tag) == WireFormat.WIRETYPE_LENGTH_DELIMITED) {
                nickname = input.readStringRequireUtf8();
            } else if (!input.skipField(tag)) {
                break;
            }
        }

        if (nickname != null && !nickname.isEmpty()) {
            var player = session.getPlayer();
            player.setNickname(nickname);
            // Rename is a user-initiated persistent change; do not wait until logout to save it.
            player.save();
            session.send(new PacketSetPlayerNameRsp(player));
        }
    }
}
