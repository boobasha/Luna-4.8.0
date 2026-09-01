package emu.grasscutter.server.packet.recv;

import emu.grasscutter.data.common.ItemParamData;
import emu.grasscutter.game.inventory.GameItem;
import emu.grasscutter.game.props.ActionReason;
import emu.grasscutter.game.shop.*;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketBuyGoodsRsp;
import emu.grasscutter.utils.Native48Codec;
import emu.grasscutter.utils.Utils;
import java.io.IOException;
import java.util.*;

@Opcodes(PacketOpcodes.BuyGoodsReq)
public class HandlerBuyGoodsReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) {
        Native48Codec.BuyGoodsRequest buyGoodsReq;
        try {
            buyGoodsReq = Native48Codec.decodeBuyGoodsRequest(payload);
        } catch (IOException exception) {
            session.send(new PacketBuyGoodsRsp(Retcode.RET_SVR_ERROR));
            return;
        }

        if (buyGoodsReq.shopType() <= 0
                || buyGoodsReq.buyCount() <= 0
                || buyGoodsReq.goodsId() <= 0) {
            session.send(new PacketBuyGoodsRsp(Retcode.RET_SVR_ERROR));
            return;
        }

        List<ShopInfo> configShop =
                session.getServer().getShopSystem().getShopDataForClientType(buyGoodsReq.shopType());
        if (configShop == null) {
            session.send(new PacketBuyGoodsRsp(Retcode.RET_SVR_ERROR));
            return;
        }

        var player = session.getPlayer();
        Optional<ShopInfo> targetGoods =
                configShop.stream()
                        .filter(goods -> goods.getGoodsId() == buyGoodsReq.goodsId())
                        .findFirst();
        if (targetGoods.isEmpty()) {
            session.send(new PacketBuyGoodsRsp(Retcode.RET_SVR_ERROR));
            return;
        }
        ShopInfo goods = targetGoods.get();

        int currentTs = Utils.getCurrentSeconds();
        ShopLimit shopLimit = player.getGoodsLimit(goods.getGoodsId());
        int bought = 0;
        if (shopLimit != null) {
            if (currentTs > shopLimit.getNextRefreshTime()) {
                shopLimit.setHasBoughtInPeriod(0);
                shopLimit.setNextRefreshTime(ShopSystem.getShopNextRefreshTime(goods));
            } else {
                bought = shopLimit.getHasBoughtInPeriod();
            }
        }

        long resultingBought = (long) bought + buyGoodsReq.buyCount();
        if (resultingBought > Integer.MAX_VALUE
                || (goods.getBuyLimit() != 0 && resultingBought > goods.getBuyLimit())) {
            session.send(new PacketBuyGoodsRsp(Retcode.RET_SHOP_BATCH_BUY_COUNT_LIMIT));
            return;
        }

        List<ItemParamData> costs =
                goods.getCostItemList() == null
                        ? new ArrayList<>()
                        : new ArrayList<>(goods.getCostItemList());
        costs.add(new ItemParamData(202, goods.getScoin()));
        costs.add(new ItemParamData(201, goods.getHcoin()));
        costs.add(new ItemParamData(203, goods.getMcoin()));
        long itemCount = (long) buyGoodsReq.buyCount() * goods.getGoodsItem().getCount();
        boolean invalidCount =
                itemCount <= 0
                        || itemCount > Integer.MAX_VALUE
                        || costs.stream()
                                .anyMatch(
                                        cost ->
                                                cost.getCount() < 0
                                                        || (long) cost.getCount()
                                                                        * buyGoodsReq.buyCount()
                                                                > Integer.MAX_VALUE);
        if (invalidCount) {
            session.send(new PacketBuyGoodsRsp(Retcode.RET_SHOP_CONTENT_NOT_MATCH));
            return;
        }
        if (!player.getInventory().payItems(costs, buyGoodsReq.buyCount())) {
            session.send(new PacketBuyGoodsRsp(Retcode.RET_SHOP_CONTENT_NOT_MATCH));
            return;
        }

        player.addShopLimit(
                goods.getGoodsId(),
                buyGoodsReq.buyCount(),
                ShopSystem.getShopNextRefreshTime(goods));
        int itemId = goods.getGoodsItem().getId();
        player.getInventory().addItem(new GameItem(itemId, (int) itemCount), ActionReason.Shop, true);
        session.send(
                new PacketBuyGoodsRsp(
                        player, buyGoodsReq.shopType(), buyGoodsReq.buyCount(), goods));
        player.save();
    }
}
