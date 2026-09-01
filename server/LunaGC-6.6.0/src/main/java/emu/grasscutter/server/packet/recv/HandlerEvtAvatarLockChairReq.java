package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.entity.EntityAvatar;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.PacketHeadOuterClass.PacketHead;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketEvtAvatarLockChairRsp;
import emu.grasscutter.utils.Native48Wire;

@Opcodes(PacketOpcodes.EvtAvatarLockChairReq)
public class HandlerEvtAvatarLockChairReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        PacketHead head = PacketHead.parseFrom(header);
        EntityAvatar entityAvatar = session.getPlayer().getTeamManager().getCurrentAvatarEntity();
        long chairId = Native48Wire.readVarint(payload, 3);
        byte[] position = Native48Wire.readBytes(payload, 15);
        session.send(new PacketEvtAvatarLockChairRsp(
                head.getClientSequenceId(), entityAvatar, chairId, position));
    }
}
