package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;
import java.util.List;

public class PacketUpdatePlayerShowNameCardListRsp extends BasePacket {
    public PacketUpdatePlayerShowNameCardListRsp(List<Integer> cardIds) {
        super(PacketOpcodes.UpdatePlayerShowNameCardListRsp);

        this.setData(Native48Wire.updatePlayerShowNameCardListResponse(cardIds, 0));
    }
}
