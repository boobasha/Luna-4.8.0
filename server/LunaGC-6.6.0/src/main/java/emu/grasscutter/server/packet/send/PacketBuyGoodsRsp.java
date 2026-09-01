package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.shop.ShopInfo;
import emu.grasscutter.game.shop.ShopLimit;
import emu.grasscutter.game.shop.ShopSystem;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.utils.Native48Wire;
import java.util.List;

public class PacketBuyGoodsRsp extends BasePacket {
    public PacketBuyGoodsRsp(Player player, int shopType, int buyCount, ShopInfo goods) {
        super(PacketOpcodes.BuyGoodsRsp);

        ShopLimit limit = player.getGoodsLimit(goods.getGoodsId());
        int boughtNum = limit == null ? 0 : limit.getHasBoughtInPeriod();
        int nextRefreshTime =
                limit == null
                        ? ShopSystem.getShopNextRefreshTime(goods)
                        : limit.getNextRefreshTime();
        List<byte[]> costItems =
                goods.getCostItemList() == null
                        ? List.of()
                        : goods.getCostItemList().stream()
                                .map(item -> Native48Wire.itemParam(item.getId(), item.getCount()))
                                .toList();
        byte[] encodedGoods =
                Native48Wire.shopGoods(
                        goods.getGoodsId(),
                        goods.getBuyLimit(),
                        Native48Wire.itemParam(
                                goods.getGoodsItem().getId(), goods.getGoodsItem().getCount()),
                        boughtNum,
                        goods.getBeginTime(),
                        goods.getEndTime(),
                        goods.getScoin(),
                        goods.getHcoin(),
                        goods.getMcoin(),
                        goods.getMinLevel(),
                        nextRefreshTime,
                        costItems,
                        goods.getPreGoodsIdList());
        this.setData(Native48Wire.buyGoodsResponse(shopType, buyCount, encodedGoods, 0));
    }

    public PacketBuyGoodsRsp(Retcode retcode) {
        super(PacketOpcodes.BuyGoodsRsp);
        this.setData(Native48Wire.buyGoodsResponse(0, 0, null, retcode.getNumber()));
    }
}
