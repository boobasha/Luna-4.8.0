package emu.grasscutter.server.packet.send;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.game.entity.EntityAvatar;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 原生 4.8 换装通知 20884（实体字段 6），2026-12-02 实测；结构相同的 3396（字段 3）是冲刺特效通知。
 * 运行目录 native48-costume-notify.txt 可覆盖为 3396 或 20884。
 */
public class PacketAvatarChangeCostumeNotify extends BasePacket {

    public PacketAvatarChangeCostumeNotify(EntityAvatar entity) {
        this(entity, readCmdId());
    }

    private PacketAvatarChangeCostumeNotify(EntityAvatar entity, int cmdId) {
        super(cmdId);
        int field = (cmdId == 20884) ? 6 : 3;
        var entity48 = Native48Wire.sceneEntityInfo48(entity.toProto().toByteArray());
        this.setData(Native48Wire.avatarChangeCostumeNotify(field, entity48));
    }

    private static int readCmdId() {
        var file = Path.of("native48-costume-notify.txt");
        try {
            if (Files.exists(file)) {
                int id = Integer.parseInt(Files.readString(file, StandardCharsets.UTF_8).trim());
                if (id == 3396 || id == 20884) return id;
            }
        } catch (Exception e) {
            Grasscutter.getLogger().warn("[4.8] cannot read native48-costume-notify.txt", e);
        }
        return PacketOpcodes.AvatarChangeCostumeNotify;
    }
}
