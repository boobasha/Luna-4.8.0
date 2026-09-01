package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.utils.Native48Codec;

@Opcodes(PacketOpcodes.SetOpenStateReq)
public class HandlerSetOpenStateReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var req = Native48Codec.decodeSetOpenStateRequest(payload);

        session.getPlayer().getProgressManager().setOpenStateFromClient(req.key(), req.value());
    }
}
