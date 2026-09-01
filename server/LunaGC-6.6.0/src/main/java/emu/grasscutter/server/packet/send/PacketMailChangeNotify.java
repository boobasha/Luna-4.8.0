package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.mail.Mail;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.EquipParamOuterClass.EquipParam;
import emu.grasscutter.net.proto.MailDataOuterClass.MailData;
import emu.grasscutter.net.proto.MailItemOuterClass.MailItem;
import emu.grasscutter.net.proto.MailTextContentOuterClass.MailTextContent;
import emu.grasscutter.utils.Native48Wire;
import java.util.*;

public class PacketMailChangeNotify extends BasePacket {

	/** 单封邮件表示客户端尚未见过的新邮件。 */
	public PacketMailChangeNotify(Player player, Mail message) {
		this(player, Collections.singletonList(message), null);
	}

	/** 邮件列表用于同步已读、星标和附件领取后的状态。 */
	public PacketMailChangeNotify(Player player, List<Mail> changedMailList) {
		this(player, changedMailList, null);
	}

	/** 删除路径传入空邮件列表和客户端可见的邮件 ID。 */
	public PacketMailChangeNotify(Player player, List<Mail> mailList, List<Integer> delMailIdList) {
        super(PacketOpcodes.MailChangeNotify);

        List<byte[]> nativeMailData = new ArrayList<>();

        if (mailList != null) {
            for (Mail message : mailList) {
                var mailTextContent = MailTextContent.newBuilder();
                mailTextContent.setTitle(message.mailContent.title);
                mailTextContent.setContent(message.mailContent.content);
                mailTextContent.setSender(message.mailContent.sender);

                List<MailItem> mailItems = new ArrayList<>();

                for (Mail.MailItem item : message.itemList) {
                    var mailItem = MailItem.newBuilder();
                    var itemParam = EquipParam.newBuilder();
                    itemParam.setItemId(item.itemId);
                    itemParam.setItemNum(item.itemCount);
                    mailItem.setEquipParam(itemParam.build());

                    mailItems.add(mailItem.build());
                }

                var mailData = MailData.newBuilder();
                mailData.setMailId(player.getMailHandler().toClientMailId(player.getMailId(message)));
                mailData.setMailTextContent(mailTextContent.build());
                mailData.addAllItemList(mailItems);
                mailData.setSendTime((int) message.sendTime);
                mailData.setExpireTime((int) message.expireTime);
                mailData.setImportance(message.importance);
                mailData.setIsRead(message.isRead);
                mailData.setIsAttachmentGot(message.isAttachmentGot);
                mailData.setCollectStateValue(message.stateValue);

				nativeMailData.add(mailData.build().toByteArray());
            }
        }

        this.setData(Native48Wire.mailChange(nativeMailData, delMailIdList));
    }
}
