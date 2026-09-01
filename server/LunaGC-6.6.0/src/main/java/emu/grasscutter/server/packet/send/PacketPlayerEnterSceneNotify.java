package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.player.Player.SceneLoadState;
import emu.grasscutter.game.props.EnterReason;
import emu.grasscutter.game.world.Position;
import emu.grasscutter.game.world.data.TeleportProperties;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.EnterTypeOuterClass.EnterType;
import emu.grasscutter.utils.Native48Wire;
import emu.grasscutter.utils.Utils;

public class PacketPlayerEnterSceneNotify extends BasePacket {

    public PacketPlayerEnterSceneNotify(Player player) {
        super(PacketOpcodes.PlayerEnterSceneNotify);

        player.setSceneLoadState(SceneLoadState.LOADING);
        player.setEnterSceneToken(Utils.randomRange(1000, 99999));

        var pos = player.getPosition();
        this.setData(
                Native48Wire.playerEnterScene(
                        player.getSceneId(),
                        player.getUid(),
                        player.getEnterSceneToken(),
                        player.getWorldLevel(),
                        pos.getX(),
                        pos.getY(),
                        pos.getZ(),
                        "3-"
                                + player.getUid()
                                + "-"
                                + (int) (System.currentTimeMillis() / 1000)
                                + "-18402",
                        1,
                        0));
    }

    public PacketPlayerEnterSceneNotify(
            Player player, EnterType type, EnterReason reason, int newScene, Position newPos) {
        this(player, player, type, reason, newScene, newPos);
    }

    public PacketPlayerEnterSceneNotify(Player player, TeleportProperties teleportProperties) {
        this(player, player, teleportProperties);
    }

    public PacketPlayerEnterSceneNotify(
            Player player,
            Player target,
            EnterType type,
            EnterReason reason,
            int newScene,
            Position newPos) {
        this(
                player,
                target,
                TeleportProperties.builder()
                        .enterType(type)
                        .enterReason(reason)
                        .sceneId(newScene)
                        .teleportTo(newPos)
                        .build());
    }

    public PacketPlayerEnterSceneNotify(
            Player player, Player target, TeleportProperties teleportProperties) {
        super(PacketOpcodes.PlayerEnterSceneNotify);

        player.setSceneLoadState(SceneLoadState.LOADING);
        player.setEnterSceneToken(Utils.randomRange(1000, 99999));

        var pos = teleportProperties.getTeleportTo();
        this.setData(
                Native48Wire.playerEnterScene(
                        teleportProperties.getSceneId(),
                        target.getUid(),
                        player.getEnterSceneToken(),
                        target.getWorld().getWorldLevel(),
                        pos.getX(),
                        pos.getY(),
                        pos.getZ(),
                        teleportProperties.getSceneId()
                                + "-"
                                + target.getUid()
                                + "-"
                                + (int) (System.currentTimeMillis() / 1000)
                                + "-18402",
                        teleportProperties.getEnterType().getNumber(),
                        teleportProperties.getDungeonId()));
    }

    public PacketPlayerEnterSceneNotify(
            Player player, int targetUid, TeleportProperties teleportProperties, boolean other) {
        super(PacketOpcodes.PlayerEnterSceneNotify);

        player.setSceneLoadState(SceneLoadState.LOADING);
        player.setEnterSceneToken(Utils.randomRange(1000, 99999));

        var pos = teleportProperties.getTeleportTo();
        var enterType =
                other
                        ? EnterType.EnterType_ENTER_OTHER_HOME.getNumber()
                        : EnterType.EnterType_ENTER_SELF_HOME.getNumber();
        this.setData(
                Native48Wire.playerEnterScene(
                        teleportProperties.getSceneId(),
                        targetUid,
                        player.getEnterSceneToken(),
                        player.getWorldLevel(),
                        pos.getX(),
                        pos.getY(),
                        pos.getZ(),
                        teleportProperties.getSceneId()
                                + "-"
                                + targetUid
                                + "-"
                                + (int) (System.currentTimeMillis() / 1000)
                                + "-105092",
                        enterType,
                        teleportProperties.getDungeonId()));
    }
}
