package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;
import java.util.ArrayList;
import java.util.LinkedHashMap;

public class PacketAvatarTeamUpdateNotify extends BasePacket {

    public PacketAvatarTeamUpdateNotify(Player player) {
        super(PacketOpcodes.AvatarTeamUpdateNotify);

        var teamManager = player.getTeamManager();
        var teams = new LinkedHashMap<Integer, byte[]>();
        var tempGuids = new ArrayList<Long>();
        if (teamManager.isUsingTrialTeam()) {
            teamManager.getActiveTeam().forEach(entity -> tempGuids.add(entity.getAvatar().getGuid()));
        } else {
            teamManager.getTeams().forEach((id, teamInfo) -> {
                var guids = new ArrayList<Long>();
                teamInfo.getAvatars().forEach(avatarId -> {
                    var avatar = player.getAvatars().getAvatarById(avatarId);
                    if (avatar != null) guids.add(avatar.getGuid());
                });
                teams.put(id, Native48Wire.avatarTeam(teamInfo.getName(), guids));
            });
        }

        this.setData(Native48Wire.avatarTeamUpdate(teams, tempGuids));
    }

    /** Used for locking/unlocking team modification. */
    public PacketAvatarTeamUpdateNotify() {
        super(PacketOpcodes.AvatarTeamUpdateNotify);

        this.setData(Native48Wire.avatarTeamUpdate(null, null));
    }
}
