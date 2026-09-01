package emu.grasscutter.server.packet.send;

import com.google.protobuf.CodedOutputStream;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import java.io.ByteArrayOutputStream;

public class PacketSetPlayerNameRsp extends BasePacket {

    public PacketSetPlayerNameRsp(Player player) throws java.io.IOException {
        super(PacketOpcodes.SetPlayerNameRsp);

        // Native REL4.8 SetPlayerNameRsp: retcode = field 6, nick_name = field 7.
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        CodedOutputStream output = CodedOutputStream.newInstance(bytes);
        output.writeInt32(6, 0);
        output.writeString(7, player.getNickname());
        output.flush();
        this.setData(bytes.toByteArray());
    }
}
