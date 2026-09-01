package emu.grasscutter.server.packet.send;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketGetScenePointRsp extends BasePacket {

    public PacketGetScenePointRsp(Player player, int sceneId) {
        super(PacketOpcodes.GetScenePointRsp);
        var unlockedPoints = player.getUnlockedScenePoints(sceneId);
        byte[] data =
                Native48Wire.getScenePointResponse(
                        sceneId, player.getUid(), unlockedPoints);
        Grasscutter.getLogger()
                .info(
                        "[4.8] GetScenePointRsp native: scene={}, unlocked={}, bytes={}",
                        sceneId,
                        unlockedPoints.size(),
                        data.length);
        this.setData(data);
    }
}
