package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketChangeAvatarRsp extends BasePacket {

    public PacketChangeAvatarRsp(long guid) {
        super(PacketOpcodes.ChangeAvatarRsp);

        this.setData(Native48Wire.changeAvatarResponse(guid, 0, 0));
    }
}
