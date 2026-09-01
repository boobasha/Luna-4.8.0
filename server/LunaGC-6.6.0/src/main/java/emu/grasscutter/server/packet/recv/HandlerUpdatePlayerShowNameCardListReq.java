package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketUpdatePlayerShowNameCardListRsp;
import emu.grasscutter.utils.Native48Codec;

@Opcodes(PacketOpcodes.UpdatePlayerShowNameCardListReq)
public class HandlerUpdatePlayerShowNameCardListReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var req = Native48Codec.decodeUpdatePlayerShowNameCardListRequest(payload);

        session.getPlayer().setShowNameCardList(req.nameCardIds());
        session.getPlayer().save();

        session.send(new PacketUpdatePlayerShowNameCardListRsp(req.nameCardIds()));
    }
}
