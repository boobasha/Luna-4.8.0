package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Codec;
import emu.grasscutter.utils.Utils;
import java.time.Instant;
import java.util.ArrayList;

public final class PacketGetAllMailResultNotify extends BasePacket {
    /**
     * @param player The player to fetch the mail for.
     * @param gifts Is the mail for gifts?
     */
    public PacketGetAllMailResultNotify(Player player, boolean gifts) {
        super(PacketOpcodes.GetAllMailResultNotify);

        var nativeMails = new ArrayList<byte[]>();
        var inbox = player.getAllMail();
        if (!gifts && inbox.size() > 0) {
            inbox.stream()
                    .filter(mail -> mail.stateValue == 1)
                    .filter(mail -> mail.expireTime > Instant.now().getEpochSecond())
                    .map(mail -> mail.toProto(player).toByteArray())
                    .forEach(nativeMails::add);
        }
        this.setData(
                Native48Codec.encodeGetAllMailResult(
                        gifts,
                        player.getUid() + "-" + Utils.getCurrentSeconds() + "-0",
                        nativeMails));
    }
}
