package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.*;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Codec;
import java.util.ArrayList;

public class PacketSetUpAvatarTeamRsp extends BasePacket {

    public PacketSetUpAvatarTeamRsp(Player player, int teamId, TeamInfo teamInfo) {
        super(PacketOpcodes.SetUpAvatarTeamRsp);

        var avatarGuids = new ArrayList<Long>();

        for (int avatarId : teamInfo.getAvatars()) {
            var avatar = player.getAvatars().getAvatarById(avatarId);
            if (avatar != null) avatarGuids.add(avatar.getGuid());
        }

        this.setData(
                Native48Codec.encodeSetUpAvatarTeamResponse(
                        player.getTeamManager().getCurrentCharacterGuid(), 0, avatarGuids, teamId));
    }
}
