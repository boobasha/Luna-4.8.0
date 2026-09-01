package emu.grasscutter.server.packet.send;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.shop.*;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;
import emu.grasscutter.utils.Utils;
import java.util.*;

public class PacketGetShopRsp extends BasePacket {
    public PacketGetShopRsp(Player player, int shopType) {
        super(PacketOpcodes.GetShopRsp);

        ShopSystem manager = Grasscutter.getGameServer().getShopSystem();
        List<byte[]> goodsList = new ArrayList<>();
        List<ShopInfo> list = manager.getShopDataForClientType(shopType);
        if (list != null) {

            for (ShopInfo info : list) {
                int currentTs = Utils.getCurrentSeconds();
                ShopLimit currentShopLimit = player.getGoodsLimit(info.getGoodsId());
                int nextRefreshTime = ShopSystem.getShopNextRefreshTime(info);
                int boughtNum = 0;

                if (currentShopLimit != null) {
                    if (currentShopLimit.getNextRefreshTime() < currentTs) {
                        currentShopLimit.setHasBoughtInPeriod(0);
                        currentShopLimit.setNextRefreshTime(nextRefreshTime);
                    }
                    boughtNum = currentShopLimit.getHasBoughtInPeriod();
                    nextRefreshTime = currentShopLimit.getNextRefreshTime();
                } else {
                    player.addShopLimit(info.getGoodsId(), 0, nextRefreshTime);
                }

                List<byte[]> costItems =
                        info.getCostItemList() == null
                                ? List.of()
                                : info.getCostItemList().stream()
                                        .map(item -> Native48Wire.itemParam(item.getId(), item.getCount()))
                                        .toList();
                goodsList.add(
                        Native48Wire.shopGoods(
                                info.getGoodsId(),
                                info.getBuyLimit(),
                                Native48Wire.itemParam(
                                        info.getGoodsItem().getId(), info.getGoodsItem().getCount()),
                                boughtNum,
                                info.getBeginTime(),
                                info.getEndTime(),
                                info.getScoin(),
                                info.getHcoin(),
                                info.getMcoin(),
                                info.getMinLevel(),
                                nextRefreshTime,
                                costItems,
                                info.getPreGoodsIdList()));
            }
        }

        player.save();
        List<byte[]> cardProductList = new ArrayList<>();
        if (shopType == 900) {
            int remainRewardDays =
                    player.inMoonCard() ? Math.max(0, player.getMoonCardRemainDays()) : 0;
            cardProductList.add(
                    Native48Wire.shopCardProduct(
                            ShopSystem.BLESS_OF_MOON_PRODUCT_ID,
                            "Tier_5",
                            300,
                            90,
                            30,
                            remainRewardDays,
                            1));
        }
        byte[] response = Native48Wire.getShopResponse(shopType, goodsList, cardProductList);
        Grasscutter.getLogger()
                .info(
                        "[4.8] 商城响应：uid={}, shopType={}, goods={}, cards={}",
                        player.getUid(),
                        shopType,
                        goodsList.size(),
                        cardProductList.size());
        this.setData(response);
    }
}
