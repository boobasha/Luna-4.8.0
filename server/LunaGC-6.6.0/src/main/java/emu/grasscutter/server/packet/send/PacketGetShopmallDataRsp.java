package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;
import java.util.List;

public class PacketGetShopmallDataRsp extends BasePacket {

    public PacketGetShopmallDataRsp() {
        super(PacketOpcodes.GetShopmallDataRsp);

        // ShopMall exposes page identifiers. Canonical resource shop ids are resolved by
        // ShopSystem when the client asks for a page.
        List<Integer> shopTypes = List.of(900, 1052, 902, 1001, 903);
        this.setData(Native48Wire.getShopmallDataResponse(shopTypes));
    }
}
