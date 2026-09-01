package emu.grasscutter.server.http.objects;

/** Static SDK responses required by the 4.8 global PC shop. */
public final class ShopWindowResponses {
    public static final String GLOBAL_PRICE_TIERS =
            """
            {"retcode":0,"message":"OK","data":{"USD":[
              {"tier_id":"Tier_1","t_price":[{"enable":1,"country":"US","currency":"USD","price":"99","symbol":"US$"}]},
              {"tier_id":"Tier_5","t_price":[{"enable":1,"country":"US","currency":"USD","price":"499","symbol":"US$"}]},
              {"tier_id":"Tier_15","t_price":[{"enable":1,"country":"US","currency":"USD","price":"1499","symbol":"US$"}]},
              {"tier_id":"Tier_30","t_price":[{"enable":1,"country":"US","currency":"USD","price":"2999","symbol":"US$"}]},
              {"tier_id":"Tier_50","t_price":[{"enable":1,"country":"US","currency":"USD","price":"4999","symbol":"US$"}]},
              {"tier_id":"Tier_60","t_price":[{"enable":1,"country":"US","currency":"USD","price":"9999","symbol":"US$"}]}
            ]}}
            """;

    public static final String GLOBAL_CURRENCY_AND_COUNTRY =
            "{\"retcode\":0,\"message\":\"OK\",\"data\":{}}";

    private ShopWindowResponses() {}
}
