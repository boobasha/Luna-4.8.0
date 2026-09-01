package emu.grasscutter.server.packet.send;

import static emu.grasscutter.config.Configuration.GAME_OPTIONS;

import emu.grasscutter.game.inventory.GameItem;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;
import java.util.ArrayList;

public class PacketPlayerStoreNotify extends BasePacket {

    public PacketPlayerStoreNotify(Player player) {
        super(PacketOpcodes.PlayerStoreNotify);

        this.buildHeader(2);

        var items = new ArrayList<byte[]>();
        for (GameItem item : player.getInventory()) {
            items.add(item.toProto().toByteArray());
        }
        this.setData(Native48Wire.playerStore(items, GAME_OPTIONS.inventoryLimits.all));
    }
}
