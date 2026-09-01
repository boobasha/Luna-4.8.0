package emu.grasscutter.server.packet.recv;

import com.google.protobuf.CodedInputStream;
import com.google.protobuf.WireFormat;
import emu.grasscutter.game.mail.Mail;
import emu.grasscutter.net.packet.Opcodes;
import emu.grasscutter.net.packet.PacketHandler;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketMailChangeNotify;

import java.util.ArrayList;
import java.util.List;

@Opcodes(PacketOpcodes.ReadMailNotify)
public class HandlerReadMailNotify extends PacketHandler {

    @Override
    public void handle(
            GameSession session,
            byte[] header,
            byte[] payload)
            throws Exception {

        var player =
                session.getPlayer();

        var mailHandler =
                player.getMailHandler();

        List<Mail> updatedMail =
                new ArrayList<>();

        for (int clientMailId : parseMailIds(payload)) {

            // 将客户端显示的邮件 ID 转为 LunaGC 内部列表索引。
            int internalIndex =
                    mailHandler.toInternalMailIndex(
                            clientMailId);

            if (internalIndex < 0) {
                continue;
            }

            Mail message =
                    player.getMail(
                            internalIndex);

            if (message == null) {
                continue;
            }

            // 已读邮件无需重复保存。
            if (message.isRead) {
                continue;
            }

            message.isRead = true;

            // 替换内部索引对应的邮件，同时持久化修改。
            if (player.replaceMailByIndex(
                    internalIndex,
                    message)) {

                updatedMail.add(
                        message);
            }
        }

        if (!updatedMail.isEmpty()) {
            session.send(
                    new PacketMailChangeNotify(
                            player,
                            updatedMail));
        }
    }

    /** 读取原生 4.8 field 2 中打包或非打包的邮件 ID。 */
    private List<Integer> parseMailIds(byte[] payload) throws Exception {
        List<Integer> ids = new ArrayList<>();
        var input = CodedInputStream.newInstance(payload);
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) {
                break;
            }
            int field = WireFormat.getTagFieldNumber(tag);
            int wireType = WireFormat.getTagWireType(tag);
            if (field == 2 && wireType == WireFormat.WIRETYPE_VARINT) {
                ids.add(input.readUInt32());
            } else if (field == 2 && wireType == WireFormat.WIRETYPE_LENGTH_DELIMITED) {
                int oldLimit = input.pushLimit(input.readRawVarint32());
                while (input.getBytesUntilLimit() > 0) {
                    ids.add(input.readUInt32());
                }
                input.popLimit(oldLimit);
            } else if (!input.skipField(tag)) {
                break;
            }
        }
        return ids;
    }
}
