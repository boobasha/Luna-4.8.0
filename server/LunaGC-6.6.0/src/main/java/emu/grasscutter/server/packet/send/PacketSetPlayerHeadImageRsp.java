package emu.grasscutter.server.packet.send;

import com.google.protobuf.CodedOutputStream;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.utils.ProfilePictureUtils;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

public class PacketSetPlayerHeadImageRsp extends BasePacket {
    /*
     * Native REL4.8, message HKICPMGLJPN (CmdID 5433):
     * OMMCPDDPIFP profile_picture = 2;
     * int32 retcode = 4;
     */
    private static final int PROFILE_PICTURE_FIELD_NUMBER = 2;
    private static final int RETCODE_FIELD_NUMBER = 4;

    public PacketSetPlayerHeadImageRsp(Player player) {
        super(PacketOpcodes.SetPlayerHeadImageRsp);

        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            CodedOutputStream output = CodedOutputStream.newInstance(baos);

            output.writeMessage(PROFILE_PICTURE_FIELD_NUMBER, ProfilePictureUtils.buildProfilePicture(player));
            output.writeInt32(RETCODE_FIELD_NUMBER, 0);

            output.flush();
            this.setData(baos.toByteArray());
        } catch (IOException e) {
            throw new RuntimeException("Failed to encode SetPlayerHeadImageRsp ", e);
        }
    }
}
