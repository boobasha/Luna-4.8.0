package emu.grasscutter.server.packet.recv;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.utils.Native48Codec;

@Opcodes(PacketOpcodes.PrivateChatReq)
public class HandlerPrivateChatReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var req = Native48Codec.decodePrivateChatRequest(payload);
        String content = req.hasText() ? "TEXT" : req.hasIcon() ? "ICON" : "NONE";

        Grasscutter.getLogger().info("PrivateChatReq: contentCase={}, targetUid={}, text='{}', icon={}", content, req.targetUid(), req.text(), req.icon());

        if (req.hasText()) {
            session
                    .getServer()
                    .getChatSystem()
                    .sendPrivateMessage(session.getPlayer(), req.targetUid(), req.text());
        } else if (req.hasIcon()) {
            session
                    .getServer()
                    .getChatSystem()
                    .sendPrivateMessage(session.getPlayer(), req.targetUid(), req.icon());
        }
    }
}
