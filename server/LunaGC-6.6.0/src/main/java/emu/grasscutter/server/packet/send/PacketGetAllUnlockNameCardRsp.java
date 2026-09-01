package emu.grasscutter.server.packet.send;

import com.google.protobuf.CodedOutputStream;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

public class PacketGetAllUnlockNameCardRsp extends BasePacket {

    public PacketGetAllUnlockNameCardRsp(Player player) {
        super(PacketOpcodes.GetAllUnlockNameCardRsp);

        // REL4.8: int32 retcode = 12; repeated uint32 name_card_list = 15.
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            CodedOutputStream output = CodedOutputStream.newInstance(bytes);
            output.writeInt32(12, 0);
            for (int nameCardId : player.getNameCardList()) {
                output.writeUInt32(15, nameCardId);
            }
            output.flush();
            this.setData(bytes.toByteArray());
        } catch (IOException exception) {
            throw new RuntimeException("Failed to encode GetAllUnlockNameCardRsp for REL4.8", exception);
        }
    }
}
