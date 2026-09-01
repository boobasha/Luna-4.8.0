package emu.grasscutter.server.packet.send;

import emu.grasscutter.data.GameData;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketPlayerWorldSceneInfoListNotify extends BasePacket {

    public PacketPlayerWorldSceneInfoListNotify(Player player) {
        super(PacketOpcodes.PlayerWorldSceneInfoListNotify);

        var sceneTags = player.getSceneTags();
        var persistedScenes = new java.util.TreeSet<Integer>();
        persistedScenes.add(player.getSceneId());
        persistedScenes.addAll(sceneTags.keySet());
        persistedScenes.addAll(player.getUnlockedSceneAreas().keySet());
        persistedScenes.addAll(player.getUnlockedScenePoints().keySet());
        persistedScenes.retainAll(GameData.getSceneDataMap().keySet());
        persistedScenes.add(player.getSceneId());

        this.setData(
                Native48Wire.playerWorldSceneInfoList(
                        persistedScenes,
                        sceneTags,
                        GameData.getMapLayerDataMap().keySet(),
                        GameData.getMapLayerFloorDataMap().keySet(),
                        GameData.getMapLayerGroupDataMap().keySet()));
    }
}
