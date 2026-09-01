package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketPlayerDataNotify extends BasePacket {

    public PacketPlayerDataNotify(Player player) {
        super(PacketOpcodes.PlayerDataNotify, 2);

        this.setData(
                Native48Wire.playerData(
                        player.getNickname(),
                        player.getRegionId(),
                        System.currentTimeMillis(),
                        true,
                        player.getProperties()));
    }
}
