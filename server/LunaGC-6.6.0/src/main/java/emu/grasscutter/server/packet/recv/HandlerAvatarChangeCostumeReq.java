package emu.grasscutter.server.packet.recv;

import com.google.protobuf.UnknownFieldSet;
import emu.grasscutter.Grasscutter;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.PacketHeadOuterClass.PacketHead;
import emu.grasscutter.net.proto.RetcodeOuterClass;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketAvatarChangeCostumeRsp;

/** 原生 4.8 AvatarChangeCostumeReq（9704）：costume_id=8，avatar_guid=15。 */
@Opcodes(PacketOpcodes.AvatarChangeCostumeReq)
public class HandlerAvatarChangeCostumeReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        // 客户端按请求序号匹配 RPC 回应，回应包头必须回填 client_sequence_id。
        int clientSequence =
                header != null && header.length > 0
                        ? PacketHead.parseFrom(header).getClientSequenceId()
                        : 0;
        var fields = UnknownFieldSet.parseFrom(payload);
        int costumeId = (int) firstVarint(fields, 8);
        long avatarGuid = firstVarint(fields, 15);

        boolean success = session.getPlayer().getAvatars().changeCostume(avatarGuid, costumeId);
        Grasscutter.getLogger()
                .info(
                        "[4.8] AvatarChangeCostumeReq: seq={}, guid={}, costume={}, success={}",
                        clientSequence,
                        avatarGuid,
                        costumeId,
                        success);

        session
                .getPlayer()
                .sendPacket(
                        success
                                ? new PacketAvatarChangeCostumeRsp(clientSequence, avatarGuid, costumeId, 0)
                                : new PacketAvatarChangeCostumeRsp(
                                        clientSequence,
                                        avatarGuid,
                                        costumeId,
                                        RetcodeOuterClass.Retcode.RET_SVR_ERROR_VALUE));
    }

    private static long firstVarint(UnknownFieldSet fields, int number) {
        if (!fields.hasField(number)) return 0;
        var list = fields.getField(number).getVarintList();
        return list.isEmpty() ? 0 : list.get(0);
    }
}
