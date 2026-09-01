package emu.grasscutter.server.packet.recv;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.game.Native48BornFlowProbe;
import emu.grasscutter.server.packet.send.*;

@Opcodes(PacketOpcodes.PlayerLoginReq)
public class HandlerPlayerLoginReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        if (session.getAccount() == null) {
            session.close();
            return;
        }

        Player player = session.getPlayer();

        boolean pickingCharacter = player.getAvatars().getAvatarCount() == 0;
        if (pickingCharacter) {
            // 禁止静默创建女主，空角色账号必须进入原生 4.8 选角状态机。
            Native48BornFlowProbe.begin(session);
        } else {
            player.onLogin();
        }

        session.send(new PacketPlayerLoginRsp(session));
        // 4.8 只会在 PlayerLoginRsp 之后消费初始 OpenState 快照。从 Player.onLogin() 发送得太早：
        // 数据包会在客户端仍处于登录状态时到达，导致数据库虽已有全部原生 4.8 状态，界面仍停留在教程默认状态。
        if (!pickingCharacter) {
            session.send(new PacketOpenStateUpdateNotify(player));
            Grasscutter.getLogger()
                    .info(
                            "[4.8] 登录响应后下发 OpenState 全量快照，states={}",
                            player.getOpenStates().size());
        }
    }
}
