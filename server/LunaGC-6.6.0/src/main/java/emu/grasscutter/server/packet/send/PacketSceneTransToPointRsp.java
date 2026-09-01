package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.RetcodeOuterClass;
import emu.grasscutter.utils.Native48Wire;

public class PacketSceneTransToPointRsp extends BasePacket {

    public PacketSceneTransToPointRsp(Player player, int pointId, int sceneId) {
        super(PacketOpcodes.SceneTransToPointRsp);

        this.setData(Native48Wire.sceneTransToPointResponse(sceneId, pointId, 0));
    }

    public PacketSceneTransToPointRsp() {
        super(PacketOpcodes.SceneTransToPointRsp);

        this.setData(
                Native48Wire.sceneTransToPointResponse(
                        0, 0, RetcodeOuterClass.Retcode.RET_SVR_ERROR_VALUE));
    }
}
