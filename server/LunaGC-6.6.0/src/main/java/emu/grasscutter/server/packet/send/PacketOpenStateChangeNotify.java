package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;
import java.util.Map;

/** 向 4.8 客户端增量更新一个或多个功能开放状态。 */
public class PacketOpenStateChangeNotify extends BasePacket {

    public PacketOpenStateChangeNotify(int openState, int value) {
        super(PacketOpcodes.OpenStateChangeNotify);

        this.setData(Native48Wire.uint32Map(Map.of(openState, value), 11));
    }

    public PacketOpenStateChangeNotify(Map<Integer, Integer> map) {
        super(PacketOpcodes.OpenStateChangeNotify);

        this.setData(Native48Wire.uint32Map(map, 11));
    }
}
