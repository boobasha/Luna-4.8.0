package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketGetMapAreaRsp extends BasePacket {

    public PacketGetMapAreaRsp() {
        super(PacketOpcodes.GetMapAreaRsp);
        this.setData(Native48Wire.getMapAreaResponse(PacketMapAreaChangeNotify.allMapAreaIds()));
    }
}
