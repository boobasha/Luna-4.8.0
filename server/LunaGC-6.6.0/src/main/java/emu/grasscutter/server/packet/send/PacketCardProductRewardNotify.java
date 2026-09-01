package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.shop.ShopSystem;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.CardProductRewardNotifyOuterClass.CardProductRewardNotify;

public class PacketCardProductRewardNotify extends BasePacket {

    public PacketCardProductRewardNotify(int remainsDay) {
        super(PacketOpcodes.CardProductRewardNotify);

        CardProductRewardNotify proto =
                CardProductRewardNotify.newBuilder()
                        .setProductId(ShopSystem.BLESS_OF_MOON_PRODUCT_ID)
                        .setHcoin(90)
                        .setRemainDays(remainsDay)
                        .build();

        // Hard code Product id keep cool 😎

        this.setData(proto);
    }
}
