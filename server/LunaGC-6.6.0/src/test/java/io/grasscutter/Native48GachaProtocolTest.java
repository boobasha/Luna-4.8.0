package io.grasscutter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import emu.grasscutter.game.gacha.GachaBannerView;
import emu.grasscutter.net.proto.DoGachaRspOuterClass.DoGachaRsp;
import emu.grasscutter.net.proto.GachaItemOuterClass.GachaItem;
import emu.grasscutter.net.proto.ItemParamOuterClass.ItemParam;
import emu.grasscutter.utils.Native48Codec;
import emu.grasscutter.utils.Native48Wire;
import emu.grasscutter.utils.Proto48;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

public final class Native48GachaProtocolTest {
    @Test
    public void decodesNativeDoGachaRequestFields() throws Exception {
        byte[] payload = HexFormat.of().parseHex("20b96052037461675804600a78ad02");

        var request = Native48Codec.decodeDoGachaRequest(payload);

        assertEquals(10, request.times());
        assertEquals("tag", request.tag());
        assertEquals(4, request.scheduleId());
        assertEquals(12345, request.gachaRandom());
        assertEquals(301, request.gachaType());
    }

    @Test
    public void encodesBannerWithoutGeneratedProtocolDto() {
        var view =
                new GachaBannerView(
                        301,
                        4,
                        100,
                        200,
                        223,
                        1,
                        10,
                        "GachaShowPanel_A193",
                        "UI_Tab_GachaShowPanel_A193",
                        90,
                        "http://localhost/records",
                        "http://localhost/details",
                        80,
                        "TITLE",
                        List.of(1091),
                        List.of(1061),
                        List.of(new GachaBannerView.UpInfo(List.of(1091), 1)),
                        true);

        var parsed = Proto48.parse(Native48Wire.gachaInfo48(view));

        assertEquals(200, parsed.number(1));
        assertEquals(100, parsed.number(3));
        assertEquals(4, parsed.number(4));
        assertEquals(223, parsed.number(5));
        assertEquals("GachaShowPanel_A193", parsed.string(6));
        assertEquals("http://localhost/records", parsed.string(7));
        assertEquals(90, parsed.number(8));
        assertEquals("UI_Tab_GachaShowPanel_A193", parsed.string(9));
        assertEquals("http://localhost/details", parsed.string(10));
        assertEquals(1, parsed.number(11));
        assertEquals(301, parsed.number(12));
        assertEquals(10, parsed.number(13));
        assertEquals(80, parsed.number(15));
        assertEquals(1091, parsed.number(97));
        assertEquals("TITLE", parsed.string(296));
        assertEquals(1, parsed.number(580));
        assertEquals(1061, parsed.number(1972));
    }

    @Test
    public void encodesNativeDoGachaResultAndNestedItem() {
        var source =
                DoGachaRsp.newBuilder()
                        .setGachaScheduleId(4)
                        .setLeftGachaTimes(99)
                        .setGachaTimes(1)
                        .setGachaTimesLimit(100)
                        .setTenCostItemId(223)
                        .setNewGachaRandom(54321)
                        .setCostItemId(223)
                        .setTenCostItemNum(10)
                        .setCostItemNum(1)
                        .setGachaType(301)
                        .addGachaItemList(
                                GachaItem.newBuilder()
                                        .setGachaItem(
                                                ItemParam.newBuilder().setItemId(11301).setCount(1)))
                        .build();

        var response = Proto48.parse(Native48Wire.doGachaResponse48(source));
        var itemBytes = response.bytes(12);

        assertEquals(4, response.number(1));
        assertEquals(99, response.number(2));
        assertEquals(54321, response.number(3));
        assertEquals(100, response.number(5));
        assertEquals(223, response.number(7));
        assertEquals(1, response.number(9));
        assertEquals(223, response.number(10));
        assertEquals(10, response.number(11));
        assertEquals(1, response.number(13));
        assertEquals(301, response.number(15));
        assertNotNull(itemBytes);

        var gachaItem = Proto48.parse(itemBytes);
        var item = Proto48.parse(gachaItem.bytes(13));
        assertEquals(11301, item.number(1));
        assertEquals(1, item.number(2));
    }
}
