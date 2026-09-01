package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketEnterSceneReadyRsp extends BasePacket {

    public PacketEnterSceneReadyRsp(Player player) {
        this(player.getEnterSceneToken());
    }

    public PacketEnterSceneReadyRsp(long token) {
        super(PacketOpcodes.EnterSceneReadyRsp, 11);
        this.setData(Native48Wire.enterSceneReadyRsp(token));
    }
}
