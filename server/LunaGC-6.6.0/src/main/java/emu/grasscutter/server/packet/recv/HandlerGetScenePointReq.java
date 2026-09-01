package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketGetScenePointRsp;
import emu.grasscutter.utils.Native48Wire;

@Opcodes(PacketOpcodes.GetScenePointReq)
public class HandlerGetScenePointReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        // Native 4.8 GetScenePointReq (28165): belong_uid=10, scene_id=12.
        long nativeSceneId = Native48Wire.readVarint(payload, 12);
        int reqSceneId =
                nativeSceneId > 0 && nativeSceneId <= Integer.MAX_VALUE
                        ? (int) nativeSceneId
                        : 0;
        int sceneId =
                (reqSceneId > 0 && reqSceneId < 100000)
                        ? reqSceneId
                        : session.getPlayer().getSceneId();
        session.send(new PacketGetScenePointRsp(session.getPlayer(), sceneId));
    }
}
