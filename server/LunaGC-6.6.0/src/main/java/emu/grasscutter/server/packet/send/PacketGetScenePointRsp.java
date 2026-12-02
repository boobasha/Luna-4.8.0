package emu.grasscutter.server.packet.send;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.data.GameData;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;

public class PacketGetScenePointRsp extends BasePacket {

    public PacketGetScenePointRsp(Player player, int sceneId) {
        super(PacketOpcodes.GetScenePointRsp);
        var unlockedPoints = player.getUnlockedScenePoints(sceneId);

        // 已解锁但默认隐藏(isModelHidden)的点：需要放进 unhide 列表，否则地图上不显示。
        var unhidePoints = new ArrayList<Integer>();
        for (var pointId : unlockedPoints) {
            if (pointId == null) continue;
            var entry = GameData.getScenePointEntryMap().get((sceneId << 16) + pointId);
            if (entry != null && entry.getPointData() != null && entry.getPointData().isModelHidden()) {
                unhidePoints.add(pointId);
            }
        }
        int[] unhideFields = readUnhideFields();

        byte[] data =
                Native48Wire.getScenePointResponse(
                        sceneId, player.getUid(), unlockedPoints, unhidePoints, unhideFields);
        Grasscutter.getLogger()
                .info(
                        "[4.8] GetScenePointRsp native: scene={}, unlocked={}, unhide={} via {}, bytes={}",
                        sceneId,
                        unlockedPoints.size(),
                        unhidePoints.size(),
                        Arrays.toString(unhideFields),
                        data.length);
        this.setData(data);
    }

    /** unhide 列表字段号：默认 1；运行目录 native48-scenepoint-unhide.txt 可覆盖（逗号分隔，0 关闭），每次发包都重读。 */
    private static int[] readUnhideFields() {
        var file = Path.of("native48-scenepoint-unhide.txt");
        try {
            if (Files.exists(file)) {
                var text = Files.readString(file, StandardCharsets.UTF_8).trim();
                return Arrays.stream(text.split("[,\s]+"))
                        .filter(s -> !s.isEmpty())
                        .mapToInt(Integer::parseInt)
                        .filter(f -> f == 1 || f == 11 || f == 5 || f == 8 || f == 9 || f == 10 || f == 14)
                        .toArray();
            }
        } catch (Exception e) {
            Grasscutter.getLogger().warn("[4.8] cannot read native48-scenepoint-unhide.txt", e);
        }
        return new int[] {1};
    }
}
