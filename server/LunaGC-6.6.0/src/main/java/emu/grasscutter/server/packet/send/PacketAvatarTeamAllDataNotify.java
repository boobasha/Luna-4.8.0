package emu.grasscutter.server.packet.send;

import emu.grasscutter.GameConstants;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.utils.Native48Wire;
import java.util.ArrayList;
import java.util.LinkedHashMap;

public class PacketAvatarTeamAllDataNotify extends BasePacket {
    public PacketAvatarTeamAllDataNotify(Player player) {
        super(PacketOpcodes.AvatarTeamAllDataNotify);

        player.getTeamManager().sanitizeAvatarTeams();

        var teamManager = player.getTeamManager();

        var teams = new LinkedHashMap<Integer, byte[]>();
        var backupOrder = new ArrayList<Integer>();

        teamManager
				.getTeams()
                .forEach(
                        (id, teamInfo) -> {
                            var guids = new ArrayList<Long>();
                            teamInfo.getAvatars().forEach(avatarId -> {
                                var avatar = player.getAvatars().getAvatarById(avatarId);
                                if (avatar != null) guids.add(avatar.getGuid());
                            });
                            teams.put(id, Native48Wire.avatarTeam(teamInfo.getName(), guids));

                            if (id > GameConstants.DEFAULT_TEAMS) {
                                backupOrder.add(id);
                            }
                        });

        var tempGuids = new ArrayList<Long>();
        if (teamManager.isUsingTrialTeam() || teamManager.isUsingTemporaryTeam()) {
            teamManager
                    .getActiveTeam()
                    .forEach(entity -> tempGuids.add(entity.getAvatar().getGuid()));
        }

        this.setData(Native48Wire.avatarTeamAllData(teams, tempGuids, backupOrder));
    }
}
