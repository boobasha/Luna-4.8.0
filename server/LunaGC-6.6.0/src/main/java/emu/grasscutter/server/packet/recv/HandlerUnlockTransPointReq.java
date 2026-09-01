package emu.grasscutter.server.packet.recv;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketGetScenePointRsp;
import emu.grasscutter.server.packet.send.PacketScenePointUnlockNotify;
import emu.grasscutter.utils.Native48Wire;

@Opcodes(PacketOpcodes.UnlockTransPointReq)
public class HandlerUnlockTransPointReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        // Native 4.8 UnlockTransPointReq (CmdId 26826): scene_id=4, point_id=9.
        // Live payload 20 03 48 06 therefore means scene 3, point 6.
        long sceneId = Native48Wire.readVarint(payload, 4);
        long pointId = Native48Wire.readVarint(payload, 9);
        if (sceneId <= 0
                || sceneId > Integer.MAX_VALUE
                || pointId <= 0
                || pointId > Integer.MAX_VALUE) {
            return;
        }

        var player = session.getPlayer();
        boolean newlyUnlocked =
                player
                        .getProgressManager()
                        .unlockTransPoint((int) sceneId, (int) pointId, false);

        // The request is idempotent. A previous build could persist the point before sending an
        // invalid 4.8 notification; after reconnect the database is therefore already unlocked,
        // but the client still needs the corrected point-list notification. Do not award items or
        // fire quest events twice -- only replay the authoritative state update.
        if (!newlyUnlocked && player.getUnlockedScenePoints((int) sceneId).contains((int) pointId)) {
            player.sendPacket(new PacketScenePointUnlockNotify((int) sceneId, (int) pointId));
        }

        // The 4.8 client does not reliably refresh the waypoint from the incremental notify
        // alone.  Login already proves that the native GetScenePointRsp (8529) layout is
        // accepted, so immediately replay the authoritative full point state after an
        // idempotent unlock.  This keeps the database as the only source of truth and avoids
        // guessing the unresolved UnlockTransPointRsp opcode.
        if (newlyUnlocked
                || player.getUnlockedScenePoints((int) sceneId).contains((int) pointId)) {
            player.sendPacket(new PacketGetScenePointRsp(player, (int) sceneId));
            Grasscutter.getLogger()
                    .info(
                            "[4.8] UnlockTransPoint immediate full sync: uid={}, scene={}, point={}, newlyUnlocked={}",
                            player.getUid(),
                            sceneId,
                            pointId,
                            newlyUnlocked);
        }

        // UnlockTransPointRsp's native 4.8 opcode is not semantically resolved yet. Never emit
        // the generated 6.6 response here; ScenePointUnlockNotify is the authoritative state
        // update and is sent by PlayerProgressManager after a successful unlock.
    }
}
