package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;
import java.util.List;

public class PacketScenePointUnlockNotify extends BasePacket {
    public PacketScenePointUnlockNotify(int sceneId, int pointId) {
        super(PacketOpcodes.ScenePointUnlockNotify);
        this.setData(Native48Wire.scenePointUnlock(sceneId, List.of(pointId)));
    }

    public PacketScenePointUnlockNotify(int sceneId, Iterable<Integer> pointIds) {
        super(PacketOpcodes.ScenePointUnlockNotify);
        this.setData(Native48Wire.scenePointUnlock(sceneId, pointIds));
    }
}
