package emu.grasscutter.server.packet.send;

import com.google.protobuf.CodedOutputStream;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.world.Scene;
import emu.grasscutter.net.packet.*;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

public class PacketSceneTimeNotify extends BasePacket {

    public PacketSceneTimeNotify(Player player) {
        this(player.getScene());
    }

    public PacketSceneTimeNotify(Scene scene) {
        super(PacketOpcodes.SceneTimeNotify);

        // Native 4.8 SceneTimeNotify wire layout (CmdId 26741):
        //   uint64 scene_time = 1; uint32 scene_id = 3; bool is_paused = 14.
        // The generated class in this tree is the 6.6 schema (fields 6/1/9), so using its
        // builder silently produces a valid protobuf with the wrong tags for the 4.8 client.
        this.setData(encode48(scene));
    }

    private static byte[] encode48(Scene scene) {
        try {
            var bytes = new ByteArrayOutputStream(24);
            var output = CodedOutputStream.newInstance(bytes);
            output.writeUInt64(1, Integer.toUnsignedLong(scene.getSceneTime()));
            output.writeUInt32(3, scene.getId());
            output.writeBool(14, scene.isPaused());
            output.flush();
            return bytes.toByteArray();
        } catch (IOException exception) {
            // ByteArrayOutputStream does not throw in practice, but CodedOutputStream exposes
            // IOException in its API. Keep packet construction failure explicit.
            throw new IllegalStateException("Failed to encode native 4.8 SceneTimeNotify", exception);
        }
    }
}
