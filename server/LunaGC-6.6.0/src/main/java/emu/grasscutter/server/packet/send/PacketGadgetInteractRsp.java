package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.entity.EntityBaseGadget;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.GadgetInteractRspOuterClass.GadgetInteractRsp;
import emu.grasscutter.net.proto.InterOpTypeOuterClass.InterOpType;
import emu.grasscutter.net.proto.InteractTypeOuterClass.InteractType;
import emu.grasscutter.net.proto.RetcodeOuterClass;
import emu.grasscutter.utils.Native48Wire;

public class PacketGadgetInteractRsp extends BasePacket {
    public PacketGadgetInteractRsp(EntityBaseGadget gadget, InteractType interact) {
        this(gadget, interact, null);
    }

    public PacketGadgetInteractRsp(
            EntityBaseGadget gadget, InteractType interact, InterOpType opType) {
        super(PacketOpcodes.GadgetInteractRsp);

        this.setData(
                Native48Wire.gadgetInteractRsp(
                        0,
                        gadget.getGadgetId(),
                        gadget.getId(),
                        opType == null ? 0 : opType.getNumber(),
                        interact.getNumber()));
    }

    public PacketGadgetInteractRsp() {
        super(PacketOpcodes.GadgetInteractRsp);

        this.setData(
                Native48Wire.gadgetInteractRsp(
                        RetcodeOuterClass.Retcode.RET_SVR_ERROR_VALUE, 0, 0, 0, 0));
    }
}
