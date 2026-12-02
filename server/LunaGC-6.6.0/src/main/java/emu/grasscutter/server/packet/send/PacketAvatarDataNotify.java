package emu.grasscutter.server.packet.send;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.game.avatar.Avatar;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Compatibility;
import emu.grasscutter.utils.Native48Wire;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

public class PacketAvatarDataNotify extends BasePacket {

    public PacketAvatarDataNotify(Player player) {
        super(PacketOpcodes.AvatarDataNotify, true);

        int costumeField = readCostumeField();
        Grasscutter.getLogger()
                .info(
                        "[4.8] avatar data owned costumes: field={}, count={}",
                        costumeField,
                        player.getCostumeList() == null ? 0 : player.getCostumeList().size());
        var avatars = new ArrayList<byte[]>();
        int skipped = 0;
        for (Avatar avatar : player.getAvatars()) {
            if (!Native48Compatibility.supportsAvatar(avatar.getAvatarId())) {
                skipped++;
                continue;
            }
            var proto = avatar.toProto();
            // 只允许 4.8 描述符中存在的字段 1 至 31 越过协议边界。
            var payload48 = Native48Wire.avatarInfo48(proto.toByteArray());
            avatars.add(payload48);
        }

        Avatar mainCharacter = player.getAvatars().getAvatarById(player.getMainCharacterId());
        if (mainCharacter != null) {
            Grasscutter.getLogger()
                    .info(
                            "[4.8] avatar data selected: main_id={}, guid={}, team_id={}, count={}, skipped_future={}",
                            mainCharacter.getAvatarId(),
                            mainCharacter.getGuid(),
                            player.getTeamManager().getCurrentTeamId(),
                            avatars.size(),
                            skipped);
            this.setData(
                    Native48Wire.avatarData(
                            avatars,
                            mainCharacter.getGuid(),
                            player.getTeamManager().getCurrentTeamId(),
                            costumeField,
                            player.getCostumeList()));
            return;
        }
        this.setData(
                Native48Wire.avatarData(
                        avatars,
                        player.getTeamManager().getCurrentCharacterGuid(),
                        player.getTeamManager().getCurrentTeamId(),
                        costumeField,
                        player.getCostumeList()));
    }

    /** 已拥有皮肤列表的 4.8 字段号：实测为 11；运行目录 native48-costume-field.txt 可覆盖，0 关闭。 */
    private static int readCostumeField() {
        var file = Path.of("native48-costume-field.txt");
        try {
            if (Files.exists(file)) {
                int field = Integer.parseInt(Files.readString(file, StandardCharsets.UTF_8).trim());
                if (field == 0 || field == 5 || field == 11 || field == 15) return field;
                Grasscutter.getLogger().warn("[4.8] ignoring invalid costume field {}", field);
            }
        } catch (Exception e) {
            Grasscutter.getLogger().warn("[4.8] cannot read native48-costume-field.txt", e);
        }
        return 11;
    }
}
