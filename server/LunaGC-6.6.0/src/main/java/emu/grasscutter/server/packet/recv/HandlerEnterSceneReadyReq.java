package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.*;
import emu.grasscutter.utils.Native48Wire;

@Opcodes(PacketOpcodes.EnterSceneReadyReq)
public class HandlerEnterSceneReadyReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) {
        var player = session.getPlayer();
        long token = Native48Wire.readVarint(payload, 11);
        if (token < 0) {
            token = player.getEnterSceneToken();
        }
        session.send(new PacketEnterScenePeerNotify(player, token));
        session.send(new PacketEnterSceneReadyRsp(token));
    }
}
