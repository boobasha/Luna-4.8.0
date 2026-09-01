package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.utils.Native48Codec;

@Opcodes(PacketOpcodes.ChangeAvatarReq)
public class HandlerChangeAvatarReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var request = Native48Codec.decodeChangeAvatarRequest(payload);

        session.getPlayer().getTeamManager().changeAvatar(request.avatarGuid());
    }
}
