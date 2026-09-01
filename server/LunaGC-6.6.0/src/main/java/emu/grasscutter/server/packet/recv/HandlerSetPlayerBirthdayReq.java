package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.mail.BirthdayMailSystem;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.SocialDetailOuterClass.SocialDetail;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.*;
import emu.grasscutter.utils.Proto48;

@Opcodes(PacketOpcodes.SetPlayerBirthdayReq)
public class HandlerSetPlayerBirthdayReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var request = Proto48.parse(payload);
        byte[] birthdayPayload = request.bytes(4);
        var birthday = Proto48.parse(birthdayPayload != null ? birthdayPayload : new byte[0]);

        // 同一角色只能设置一次生日。
        if (session.getPlayer().hasBirthday()) {
            session.send(new PacketSetPlayerBirthdayRsp(7009));
            return;
        }

        int month = (int) birthday.number(1);
        int day = (int) birthday.number(2);

        // 拒绝不存在的月份或日期。
        if (!isValidBirthday(month, day)) {
            session.send(new PacketSetPlayerBirthdayRsp(7022));
            return;
        }

        var player = session.getPlayer();
        player.setBirthday(day, month);
        player.save();

        SocialDetail.Builder detail = player.getSocialDetail();
        session.send(new PacketSetPlayerBirthdayRsp(player));
        session.send(new PacketGetPlayerSocialDetailRsp(detail));

        // 当天的每日重置可能已经完成，需要立即补做生日邮件检查。
        BirthdayMailSystem.checkAndSend(player);
    }

    private boolean isValidBirthday(int month, int day) {

        switch (month) {
            case 1:
            case 3:
            case 5:
            case 7:
            case 8:
            case 10:
            case 12:
                return day > 0 && day <= 31;
            case 4:
            case 6:
            case 9:
            case 11:
                return day > 0 && day <= 30;
            case 2:
                return day > 0 && day <= 29;
        }

        return false;
    }
}
