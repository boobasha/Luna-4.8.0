package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Codec;

public class PacketWearEquipRsp extends BasePacket {

    public PacketWearEquipRsp(long avatarGuid, long equipGuid) {
        super(PacketOpcodes.WearEquipRsp);

        this.setData(Native48Codec.encodeWearEquipResponse(avatarGuid, equipGuid, 0));
    }
}
