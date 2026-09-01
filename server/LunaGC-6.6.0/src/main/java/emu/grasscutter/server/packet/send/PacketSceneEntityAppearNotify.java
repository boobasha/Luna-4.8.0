package emu.grasscutter.server.packet.send;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.game.entity.GameEntity;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;
import emu.grasscutter.net.proto.VisionTypeOuterClass.VisionType;
import java.util.Collection;
import java.util.List;

public class PacketSceneEntityAppearNotify extends BasePacket {

    public PacketSceneEntityAppearNotify(GameEntity entity) {
        this(List.of(entity), VisionType.VisionType_VISION_BORN, 0);
    }

    public PacketSceneEntityAppearNotify(GameEntity entity, VisionType vision, int param) {
        this(List.of(entity), vision, param);
    }

    public PacketSceneEntityAppearNotify(Player player) {
        this(player.getTeamManager().getCurrentAvatarEntity());
    }

    public PacketSceneEntityAppearNotify(
            Collection<? extends GameEntity> entities, VisionType visionType) {
        this(entities, visionType, 0);
    }

    private PacketSceneEntityAppearNotify(
            Collection<? extends GameEntity> entities, VisionType visionType, int param) {
        super(PacketOpcodes.SceneEntityAppearNotify, true);

        var entityBlobs = new java.util.ArrayList<byte[]>();
        entities.forEach(
                e -> {
                    var proto = e.toProto();
                    // 通过完整的原生 4.8 descriptor 重编码。它保留 4.8 的全部字段
                    // （包括尚未命名的字段），同时阻止 6.6 新增字段进入客户端。
                    var payload48 = Native48Wire.sceneEntityInfo48(proto.toByteArray());
                    entityBlobs.add(payload48);
                    if (proto.hasAvatar()) {
                        Grasscutter.getLogger()
                                .info(
                                        "[4.8] avatar entity appear: entity_id={}, avatar_id={}, type={}, inner_bytes={}",
                                        proto.getEntityId(),
                                        proto.getAvatar().getAvatarId(),
                                        proto.getEntityTypeValue(),
                                        payload48.length);
                    } else if (proto.hasMonster()) {
                        Grasscutter.getLogger()
                                .info(
                                        "[4.8] monster entity appear: entity_id={}, monster_id={}, group_id={}, config_id={}, type={}, inner_bytes={}",
                                        proto.getEntityId(),
                                        proto.getMonster().getMonsterId(),
                                        proto.getMonster().getGroupId(),
                                        proto.getMonster().getConfigId(),
                                        proto.getEntityTypeValue(),
                                        payload48.length);
                    }
                });
        this.setData(Native48Wire.sceneEntityAppear(entityBlobs, visionType.getNumber(), param));
    }
}
