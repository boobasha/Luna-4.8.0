package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.avatar.Avatar;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketAvatarAddNotify extends BasePacket {

    public PacketAvatarAddNotify(Avatar avatar, boolean addedToTeam) {
        super(PacketOpcodes.AvatarAddNotify);

        byte[] avatarInfo = Native48Wire.avatarInfo48(avatar.toProto().toByteArray());
        this.setData(Native48Wire.avatarAdd(avatarInfo, addedToTeam));
    }
}
