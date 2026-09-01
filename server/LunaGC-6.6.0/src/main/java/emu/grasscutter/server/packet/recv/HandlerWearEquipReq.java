package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketWearEquipRsp;
import emu.grasscutter.utils.Native48Codec;

@Opcodes(PacketOpcodes.WearEquipReq)
public class HandlerWearEquipReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var request = Native48Codec.decodeWearEquipRequest(payload);

        if (session.getPlayer().getInventory().equipItem(request.avatarGuid(), request.equipGuid())) {
            session.send(new PacketWearEquipRsp(request.avatarGuid(), request.equipGuid()));
        }
    }
}
