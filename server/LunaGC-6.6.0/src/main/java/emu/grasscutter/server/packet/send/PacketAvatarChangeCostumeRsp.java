package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketAvatarChangeCostumeRsp extends BasePacket {

    public PacketAvatarChangeCostumeRsp(long avatarGuid, int costumeId) {
        this(0, avatarGuid, costumeId, 0);
    }

    /** clientSequence 为对应请求包头的 client_sequence_id，客户端据此结束等待。 */
    public PacketAvatarChangeCostumeRsp(
            int clientSequence, long avatarGuid, int costumeId, int retcode) {
        super(PacketOpcodes.AvatarChangeCostumeRsp, clientSequence);
        this.setData(Native48Wire.avatarChangeCostumeRsp(avatarGuid, costumeId, retcode));
    }
}
