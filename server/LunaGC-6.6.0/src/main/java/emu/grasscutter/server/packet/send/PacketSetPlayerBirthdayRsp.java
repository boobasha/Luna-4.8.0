package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketSetPlayerBirthdayRsp extends BasePacket {

    public PacketSetPlayerBirthdayRsp(int retCode) {
        super(PacketOpcodes.SetPlayerBirthdayRsp);

        this.setData(Native48Wire.setPlayerBirthdayResponse(0, 0, retCode));
    }

    public PacketSetPlayerBirthdayRsp(Player player) {
        super(PacketOpcodes.SetPlayerBirthdayRsp);

        this.setData(
                Native48Wire.setPlayerBirthdayResponse(
                        player.getBirthday().getMonth(), player.getBirthday().getDay(), 0));
    }
}
