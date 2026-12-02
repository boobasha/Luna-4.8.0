package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;
import java.util.ArrayList;
import java.util.List;

/**
 * 原生 4.8 MapAreaChangeNotify（24143）。
 *
 * <p>地图上的分块（例如希穆兰卡的三块区域）由 MapArea 开放状态控制；未开放的分块不显示地图和传送点。
 * 4.8 的 GetMapAreaReq 编号尚未确认，因此登录时主动下发全量开放。
 */
public class PacketMapAreaChangeNotify extends BasePacket {
    public static final int MAX_MAP_AREA_ID = 500;

    public static List<Integer> allMapAreaIds() {
        var ids = new ArrayList<Integer>(MAX_MAP_AREA_ID);
        for (int i = 1; i <= MAX_MAP_AREA_ID; i++) {
            ids.add(i);
        }
        return ids;
    }

    public PacketMapAreaChangeNotify() {
        super(PacketOpcodes.MapAreaChangeNotify);
        this.setData(Native48Wire.mapAreaChange(allMapAreaIds()));
    }
}
