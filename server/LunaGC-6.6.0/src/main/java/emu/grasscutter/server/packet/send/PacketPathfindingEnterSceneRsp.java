package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketPathfindingEnterSceneRsp extends BasePacket {

    public PacketPathfindingEnterSceneRsp(int clientSequence) {
        super(PacketOpcodes.PathfindingEnterSceneRsp);
    }

    public PacketPathfindingEnterSceneRsp(byte[] requestPayload) {
        super(PacketOpcodes.PathfindingEnterSceneRsp);
        this.setData(Native48Wire.pathfindingEnterSceneRsp(requestPayload));
    }
}
