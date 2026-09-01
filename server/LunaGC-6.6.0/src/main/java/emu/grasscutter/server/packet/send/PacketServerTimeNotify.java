package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketServerTimeNotify extends BasePacket {

    public PacketServerTimeNotify() {
        super(PacketOpcodes.ServerTimeNotify);

        this.setData(Native48Wire.serverTime(System.currentTimeMillis()));
    }
}
