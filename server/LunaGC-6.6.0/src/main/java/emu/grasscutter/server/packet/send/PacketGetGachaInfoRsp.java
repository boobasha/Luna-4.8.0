package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.gacha.GachaSystem;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;
import java.util.ArrayList;

public class PacketGetGachaInfoRsp extends BasePacket {

    public PacketGetGachaInfoRsp(GachaSystem manager, Player player) {
        super(PacketOpcodes.GetGachaInfoRsp);

        var gachaInfos = new ArrayList<byte[]>();
        manager.getActiveBannerViews(player)
                .forEach(info -> gachaInfos.add(Native48Wire.gachaInfo48(info)));
        this.setData(Native48Wire.getGachaInfoResponse(gachaInfos, 12345, 0));
    }
}
