package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.utils.Native48Wire;

/** 原生 4.8 登录状态确认包。 */
public class PacketPlayerLoginRsp extends BasePacket {
    public PacketPlayerLoginRsp(GameSession session) {
        super(PacketOpcodes.PlayerLoginRsp, true);
        this.setData(Native48Wire.playerLoginRsp(session.getPlayer().getUid()));
    }
}
