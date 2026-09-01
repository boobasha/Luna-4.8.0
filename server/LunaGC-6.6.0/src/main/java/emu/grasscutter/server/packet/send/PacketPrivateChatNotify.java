package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.ChatInfoOuterClass.ChatInfo;
import emu.grasscutter.utils.Native48Codec;

public class PacketPrivateChatNotify extends BasePacket {
    private final ChatInfo info;

    public PacketPrivateChatNotify(int senderId, int recvId, String message) {
        super(PacketOpcodes.PrivateChatNotify);

        ChatInfo info =
                ChatInfo.newBuilder()
                        .setTime((int) (System.currentTimeMillis() / 1000))
                        .setUid(senderId)
                        .setToUid(recvId)
                        .setText(message)
                        .build();
        this.info = info;

        this.setData(
                Native48Codec.encodePrivateChatNotify(
                        senderId, info.getTime(), message, null));
    }

    public PacketPrivateChatNotify(int senderId, int recvId, int emote) {
        super(PacketOpcodes.PrivateChatNotify);

        ChatInfo info =
                ChatInfo.newBuilder()
                        .setTime((int) (System.currentTimeMillis() / 1000))
                        .setUid(senderId)
                        .setToUid(recvId)
                        .setIcon(emote)
                        .build();
        this.info = info;

        this.setData(
                Native48Codec.encodePrivateChatNotify(
                        senderId, info.getTime(), null, emote));
    }

    public ChatInfo getChatInfo() {
        return this.info;
    }
}
