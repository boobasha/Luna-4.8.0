package emu.grasscutter.server.packet.recv;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketDoGachaRsp;
import emu.grasscutter.utils.Native48Codec;
import java.io.IOException;

@Opcodes(PacketOpcodes.DoGachaReq)
public class HandlerDoGachaReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) {
        final Native48Codec.DoGachaRequest req;
        try {
            req = Native48Codec.decodeDoGachaRequest(payload);
        } catch (IOException | RuntimeException exception) {
            session.send(new PacketDoGachaRsp(Retcode.RET_SVR_ERROR));
            return;
        }

        Grasscutter.getLogger()
                .info(
                        "[4.8] DoGachaReq decoded: uid={}, scheduleId={}, times={}, random={}, type={}, bytes={}",
                        session.getPlayer().getUid(),
                        req.scheduleId(),
                        req.times(),
                        req.gachaRandom(),
                        req.gachaType(),
                        payload == null ? 0 : payload.length);

        session
                .getServer()
                .getGachaSystem()
                .doPulls(session.getPlayer(), req.scheduleId(), req.times());
    }
}
