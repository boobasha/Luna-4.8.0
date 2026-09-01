package emu.grasscutter.server.packet.send;

import com.google.protobuf.CodedOutputStream;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.SocialDetailOuterClass.SocialDetail;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

public class PacketGetPlayerSocialDetailRsp extends BasePacket {

    public PacketGetPlayerSocialDetailRsp(SocialDetail.Builder detail) {
        super(PacketOpcodes.GetPlayerSocialDetailRsp);

        // 原生 4.8 响应外层为 27437：资料字段 9，错误码字段 10。
        // 社交资料的核心字段 1 到 26 与当前服务端模型线格式兼容。
        try {
            var buffer = new ByteArrayOutputStream();
            var output = CodedOutputStream.newInstance(buffer);
            if (detail != null) {
                output.writeByteArray(9, detail.build().toByteArray());
            } else {
                output.writeInt32(10, -1);
            }
            output.flush();
            this.setData(buffer.toByteArray());
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to encode native 4.8 social detail response", exception);
        }
    }
}
