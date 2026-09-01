package emu.grasscutter.server.packet.send;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.excels.OpenStateData;
import emu.grasscutter.game.player.*;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;
import emu.grasscutter.utils.Native48OpenStates;
import java.util.LinkedHashMap;

/** 登录时全量替换客户端的原生 4.8 功能开放状态映射。 */
public class PacketOpenStateUpdateNotify extends BasePacket {
    public PacketOpenStateUpdateNotify(Player player) {
        super(PacketOpcodes.OpenStateUpdateNotify);

        var states = collectStates(player);

        Grasscutter.getLogger()
                .info(
                        "[4.8] OpenState bootstrap: uid={}, nativeEntries={}, sourceEntries={}, "
                                + "gacha={}, shop={}, guideGacha={}, teleportHud={}",
                        player.getUid(),
                        states.size(),
                        GameData.getOpenStateList().size(),
                        states.getOrDefault(Native48OpenStates.GACHA, 0),
                        states.getOrDefault(Native48OpenStates.SHOP_MALL, 0),
                        states.getOrDefault(Native48OpenStates.GUIDE_GACHA, 0),
                        states.getOrDefault(2101, 0));

        this.setData(Native48Wire.uint32Map(states, 11));
    }

    /** 构造原生 4.8 客户端使用的完整状态快照。 */
    public static LinkedHashMap<Integer, Integer> collectStates(Player player) {
        var states = new LinkedHashMap<Integer, Integer>();
        GameData.getOpenStateList().stream()
                .map(OpenStateData::getId)
                .filter(Native48OpenStates::contains)
                .forEach(id -> states.put(id, player.getOpenStates().getOrDefault(id, 0)));
        // 一次性引导与全局区域限制不得作为普通功能状态长期启用。
        states.put(Native48OpenStates.GUIDE_GACHA, 0);
        states.put(48, 0);
        return states;
    }
}
