package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketGetShopRsp;
import emu.grasscutter.utils.Native48Codec;
import java.io.IOException;

@Opcodes(PacketOpcodes.GetShopReq)
public class HandlerGetShopReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) {
        try {
            var request = Native48Codec.decodeGetShopRequest(payload);
            session.send(new PacketGetShopRsp(session.getPlayer(), request.shopType()));
        } catch (IOException exception) {
            session.send(new PacketGetShopRsp(session.getPlayer(), 0));
        }
    }
}
