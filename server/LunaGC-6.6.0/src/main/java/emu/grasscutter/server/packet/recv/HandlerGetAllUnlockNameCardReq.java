package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;

@Opcodes(PacketOpcodes.GetAllUnlockNameCardReq)
public class HandlerGetAllUnlockNameCardReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        // 实机已经排除旧候选 25489：它会触发地图选择成功界面，而不是填充名片列表。
        // 保留已确认的请求处理器用于继续取证，在真实响应编号确认前禁止发送无关数据包。
    }
}
