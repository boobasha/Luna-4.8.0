package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.inventory.GameItem;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class PacketStoreItemChangeNotify extends BasePacket {

    private PacketStoreItemChangeNotify() {
        super(PacketOpcodes.StoreItemChangeNotify);
    }

    public PacketStoreItemChangeNotify(GameItem item) {
        this();

        this.setData(
                Native48Wire.storeItemChange(List.of(item.toProto().toByteArray())));
    }

    public PacketStoreItemChangeNotify(Collection<GameItem> items) {
        this();

        var nativeItems = new ArrayList<byte[]>(items.size());
        items.forEach(item -> nativeItems.add(item.toProto().toByteArray()));
        this.setData(Native48Wire.storeItemChange(nativeItems));
    }
}
