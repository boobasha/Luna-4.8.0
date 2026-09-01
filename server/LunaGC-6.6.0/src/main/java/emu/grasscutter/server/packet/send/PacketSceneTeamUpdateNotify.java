package emu.grasscutter.server.packet.send;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;
import java.util.ArrayList;

public class PacketSceneTeamUpdateNotify extends BasePacket {
    public PacketSceneTeamUpdateNotify(Player player) {
        super(PacketOpcodes.SceneTeamUpdateNotify);

        var avatars = new ArrayList<byte[]>();

        for (var p : player.getWorld().getPlayers()) {
            for (var entityAvatar : p.getTeamManager().getActiveTeam(true)) {
                boolean current = p.getTeamManager().getCurrentAvatarEntity() == entityAvatar;
                byte[] child =
                        Native48Wire.sceneTeamAvatar(
                                Native48Wire.avatarInfo48(
                                        entityAvatar.getAvatar().toProto().toByteArray()),
                                Native48Wire.sceneEntityInfo48(
                                        entityAvatar.toProto().toByteArray()),
                                Native48Wire.sceneAvatarInfo48(
                                        entityAvatar.getSceneAvatarInfo().toByteArray()),
                                entityAvatar.getAbilityControlBlock().toByteArray(),
                                entityAvatar.getId(),
                                entityAvatar.getWeaponEntityId(),
                                entityAvatar.getAvatar().getWeaponNotNull().getGuid(),
                                p.getSceneId(),
                                p.getUid(),
                                entityAvatar.getAvatar().getGuid(),
                                current);
                avatars.add(child);
                Grasscutter.getLogger()
                        .info(
                                "[4.8] scene team avatar: avatar_id={}, entity_id={}, guid={}, current={}, child_bytes={}",
                                entityAvatar.getAvatar().getAvatarId(),
                                entityAvatar.getId(),
                                entityAvatar.getAvatar().getGuid(),
                                current,
                                child.length);
            }
        }

        this.setData(Native48Wire.sceneTeamUpdate(avatars, player.getWorld().isMultiplayer()));
    }
}
