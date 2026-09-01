package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketUpdatePlayerShowAvatarListRsp;
import emu.grasscutter.utils.Native48Codec;

@Opcodes(PacketOpcodes.UpdatePlayerShowAvatarListReq)
public class HandlerUpdatePlayerShowAvatarListReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var req = Native48Codec.decodeUpdatePlayerShowAvatarListRequest(payload);

        session.getPlayer().setShowAvatars(req.showAvatar());
        session.getPlayer().setShowAvatarList(req.avatarIds());
        session.getPlayer().save();

        session.send(new PacketUpdatePlayerShowAvatarListRsp(req.showAvatar(), req.avatarIds()));
    }
}
