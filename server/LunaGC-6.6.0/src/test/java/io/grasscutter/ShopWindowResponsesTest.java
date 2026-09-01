package io.grasscutter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import emu.grasscutter.server.http.objects.ShopWindowResponses;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;

public final class ShopWindowResponsesTest {
    @Test
    public void exposesGlobalPriceTierShapeRequiredByThe48Client() {
        var root = JsonParser.parseString(ShopWindowResponses.GLOBAL_PRICE_TIERS).getAsJsonObject();
        var usdTiers = root.getAsJsonObject("data").getAsJsonArray("USD");

        assertEquals(0, root.get("retcode").getAsInt());
        assertEquals(6, usdTiers.size());
        assertTrue(
                StreamSupport.stream(usdTiers.spliterator(), false)
                        .map(element -> element.getAsJsonObject())
                        .anyMatch(
                                tier ->
                                        tier.get("tier_id").getAsString().equals("Tier_5")
                                                && tier.getAsJsonArray("t_price")
                                                        .get(0)
                                                        .getAsJsonObject()
                                                        .get("price")
                                                        .getAsString()
                                                        .equals("499")));
    }
}
