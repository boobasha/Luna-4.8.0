package io.grasscutter;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import emu.grasscutter.utils.Native48Codec;
import emu.grasscutter.utils.Native48Wire;
import emu.grasscutter.utils.Proto48;
import emu.grasscutter.game.shop.ShopSystem;
import java.io.ByteArrayOutputStream;
import java.util.List;
import org.junit.jupiter.api.Test;

public final class Native48ShopProtocolTest {
    @Test
    public void decodesGetShopRequest() throws Exception {
        byte[] request = message(output -> writeUInt(output, 8, 1001));

        assertEquals(1001, Native48Codec.decodeGetShopRequest(request).shopType());
    }

    @Test
    public void decodesBuyGoodsRequest() throws Exception {
        byte[] goods = message(output -> writeUInt(output, 9, 12345));
        byte[] request =
                message(
                        output -> {
                            writeBytes(output, 5, goods);
                            writeUInt(output, 6, 1001);
                            writeUInt(output, 9, 10);
                        });

        var decoded = Native48Codec.decodeBuyGoodsRequest(request);

        assertEquals(1001, decoded.shopType());
        assertEquals(10, decoded.buyCount());
        assertEquals(12345, decoded.goodsId());
    }

    @Test
    public void encodesBuyGoodsResponse() {
        byte[] goods = message(output -> writeUInt(output, 9, 12345));

        byte[] response = Native48Wire.buyGoodsResponse(1001, 10, goods, 0);
        var parsed = Proto48.parse(response);

        assertEquals(1001, parsed.number(7));
        assertEquals(10, parsed.number(8));
        assertArrayEquals(goods, parsed.bytes(5));
        assertArrayEquals(goods, parsed.bytes(10));
        assertEquals(0, parsed.number(13));
    }

    @Test
    public void encodesNative48ShopGoodsCurrencies() {
        byte[] goods =
                Native48Wire.shopGoods(
                        106001,
                        1,
                        Native48Wire.itemParam(340000, 1),
                        0,
                        1,
                        1924992000,
                        500,
                        160,
                        1680,
                        4,
                        0,
                        List.of(),
                        List.of());

        var parsed = Proto48.parse(goods);

        assertEquals(500, parsed.number(1));
        assertEquals(4, parsed.number(2));
        assertEquals(106001, parsed.number(9));
        assertEquals(160, parsed.number(13));
        assertEquals(1680, parsed.number(14));
    }

    @Test
    public void encodesRecommendedMoonCardProduct() {
        byte[] card =
                Native48Wire.shopCardProduct(
                        ShopSystem.BLESS_OF_MOON_PRODUCT_ID, "Tier_5", 300, 90, 30, 12, 1);
        byte[] response = Native48Wire.getShopResponse(900, List.of(), List.of(card));

        var shop = Proto48.parse(Proto48.parse(response).bytes(13));
        var product = Proto48.parse(shop.bytes(6));

        assertEquals(900, shop.number(7));
        assertEquals("ys_glb_blessofmoon_tier5", product.string(1));
        assertEquals("Tier_5", product.string(2));
        assertEquals(300, product.number(3));
        assertEquals(90, product.number(4));
        assertEquals(30, product.number(5));
        assertEquals(12, product.number(6));
        assertEquals(1, product.number(7));
    }

    @Test
    public void encodesBuyGoodsError() {
        byte[] response = Native48Wire.buyGoodsResponse(0, 0, null, -1);

        assertEquals(-1L, Proto48.parse(response).number(13));
    }

    @Test
    public void rejectsMalformedBuyGoodsRequest() {
        byte[] request = new byte[] {42, 2, 72};

        assertThrows(
                java.io.IOException.class,
                () -> Native48Codec.decodeBuyGoodsRequest(request));
    }

    private static byte[] message(Writer writer) {
        var output = new ByteArrayOutputStream();
        writer.write(output);
        return output.toByteArray();
    }

    private static void writeBytes(ByteArrayOutputStream output, int field, byte[] value) {
        writeVarint(output, ((long) field << 3) | 2);
        writeVarint(output, value.length);
        output.writeBytes(value);
    }

    private static void writeUInt(ByteArrayOutputStream output, int field, int value) {
        writeVarint(output, (long) field << 3);
        writeVarint(output, Integer.toUnsignedLong(value));
    }

    private static void writeVarint(ByteArrayOutputStream output, long value) {
        while ((value & ~0x7fL) != 0) {
            output.write((int) ((value & 0x7f) | 0x80));
            value >>>= 7;
        }
        output.write((int) value);
    }

    @FunctionalInterface
    private interface Writer {
        void write(ByteArrayOutputStream output);
    }
}
