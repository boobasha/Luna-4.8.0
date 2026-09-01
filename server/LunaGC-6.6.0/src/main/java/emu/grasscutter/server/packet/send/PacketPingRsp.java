package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketPingRsp extends BasePacket {

    public PacketPingRsp(int clientSeq, int time, int seq) {
        super(PacketOpcodes.PingRsp, clientSeq);

        this.setData(Native48Wire.pingRsp(time));
    }
}
