package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.utils.Native48Codec;

@Opcodes(PacketOpcodes.PullPrivateChatReq)
public class HandlerPullPrivateChatReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        int targetUid = Native48Codec.decodePullPrivateChatTargetUid(payload);

        session
                .getServer()
                .getChatSystem()
                .handlePullPrivateChatReq(session.getPlayer(), targetUid);

        // session.send(new PacketPullPrivateChatRsp(req.getTargetUid()));
    }
}
