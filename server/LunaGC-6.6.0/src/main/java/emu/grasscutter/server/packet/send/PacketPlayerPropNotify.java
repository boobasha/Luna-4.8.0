package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.props.PlayerProperty;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketPlayerPropNotify extends BasePacket {

    public PacketPlayerPropNotify(Player player, PlayerProperty prop) {
        super(PacketOpcodes.PlayerPropNotify);

        this.buildHeader(0);

        this.setData(Native48Wire.playerProp(prop.getId(), player.getProperty(prop)));
    }
}
