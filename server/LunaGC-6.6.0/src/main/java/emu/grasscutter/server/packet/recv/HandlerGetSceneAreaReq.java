package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketGetSceneAreaRsp;
import emu.grasscutter.utils.Native48Wire;

@Opcodes(PacketOpcodes.GetSceneAreaReq)
public class HandlerGetSceneAreaReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        // Native 4.8 GetSceneAreaReq(26405): scene_id=13, belong_uid=8.
        int sceneId = (int) Native48Wire.readVarint(payload, 13);
        if (sceneId <= 0) {
            sceneId = session.getPlayer().getSceneId();
        }
        session.send(new PacketGetSceneAreaRsp(session.getPlayer(), sceneId));
    }
}
