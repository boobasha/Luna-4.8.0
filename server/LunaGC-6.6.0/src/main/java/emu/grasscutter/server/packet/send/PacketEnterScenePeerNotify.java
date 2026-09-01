package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketEnterScenePeerNotify extends BasePacket {

    public PacketEnterScenePeerNotify(Player player) {
        this(player, player.getEnterSceneToken());
    }

    public PacketEnterScenePeerNotify(Player player, long token) {
        super(PacketOpcodes.EnterScenePeerNotify);
        this.setData(
                Native48Wire.enterScenePeer(
                        token,
                        player.getPeerId(),
                        player.getWorld().getHost().getPeerId(),
                        player.getSceneId()));
    }
}
