package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.quest.enums.QuestContent;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.GadgetInteractReqOuterClass.GadgetInteractReq;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.utils.Native48Wire;

@Opcodes(PacketOpcodes.GadgetInteractReq)
public class HandlerGadgetInteractReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        // Native 4.8 is not wire-compatible with the generated 6.6 message.
        // Normalize only the six fields proven by the 4.8 descriptor/trace:
        // ui=1, condense=5, gadget=7, entity=8, op=9, resin=11.
        GadgetInteractReq req =
                GadgetInteractReq.newBuilder()
                        .setUiInteractId((int) Native48Wire.readVarint(payload, 1))
                        .setIsUseCondenseResin(Native48Wire.readVarint(payload, 5) != 0)
                        .setGadgetId((int) Native48Wire.readVarint(payload, 7))
                        .setGadgetEntityId((int) Native48Wire.readVarint(payload, 8))
                        .setOpTypeValue((int) Native48Wire.readVarint(payload, 9))
                        .setResinCostTypeValue((int) Native48Wire.readVarint(payload, 11))
                        .build();

        session
                .getPlayer()
                .getQuestManager()
                .queueEvent(QuestContent.QUEST_CONTENT_INTERACT_GADGET, req.getGadgetId());
        session.getPlayer().interactWith(req.getGadgetEntityId(), req);
    }
}
