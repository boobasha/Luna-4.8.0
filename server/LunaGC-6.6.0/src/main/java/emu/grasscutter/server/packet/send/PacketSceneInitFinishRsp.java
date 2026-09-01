package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketSceneInitFinishRsp extends BasePacket {

    public PacketSceneInitFinishRsp(Player player) {
        super(PacketOpcodes.SceneInitFinishRsp, 11);

        this.setData(Native48Wire.sceneInitFinishRsp(player.getEnterSceneToken()));
    }
}
