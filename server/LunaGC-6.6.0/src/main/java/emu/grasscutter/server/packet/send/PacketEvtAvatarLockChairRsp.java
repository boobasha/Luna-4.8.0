package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.entity.EntityAvatar;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketEvtAvatarLockChairRsp extends BasePacket {
    public PacketEvtAvatarLockChairRsp(
            int clientSequence, EntityAvatar entityAvatar, long chairId, byte[] position) {
        super(PacketOpcodes.EvtAvatarLockChairRsp);
        this.setData(Native48Wire.evtAvatarLockChairResponse(
                entityAvatar.getId(), chairId, position));
    }
}
