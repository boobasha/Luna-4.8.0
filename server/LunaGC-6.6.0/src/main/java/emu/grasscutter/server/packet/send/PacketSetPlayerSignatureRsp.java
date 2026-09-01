package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.utils.Native48Wire;

public class PacketSetPlayerSignatureRsp extends BasePacket {

    public PacketSetPlayerSignatureRsp(Player player) {
        super(PacketOpcodes.SetPlayerSignatureRsp);

        this.setData(Native48Wire.setPlayerSignatureResponse(player.getSignature()));
    }
}
