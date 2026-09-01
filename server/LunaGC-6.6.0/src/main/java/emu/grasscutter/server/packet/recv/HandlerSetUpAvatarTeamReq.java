package emu.grasscutter.server.packet.recv;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.utils.Native48Codec;

@Opcodes(PacketOpcodes.SetUpAvatarTeamReq)
public class HandlerSetUpAvatarTeamReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var request = Native48Codec.decodeSetUpAvatarTeamRequest(payload);

        Grasscutter.getLogger()
                .info(
                        "[4.8] SetUpAvatarTeamReq(21020): uid={}, teamId={}, avatars={}, currentGuidPresent={}",
                        session.getPlayer().getUid(),
                        request.teamId(),
                        request.avatarGuids().size(),
                        request.currentAvatarGuid() != 0);

        session
                .getPlayer()
                .getTeamManager()
                .setupAvatarTeam(request.teamId(), request.avatarGuids());
    }
}
