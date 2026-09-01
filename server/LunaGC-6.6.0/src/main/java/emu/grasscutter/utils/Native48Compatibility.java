package emu.grasscutter.utils;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** 由同版本客户端资源生成的原生 4.8 内容兼容边界。 */
public final class Native48Compatibility {
    private static final Set<Integer> AVATAR_IDS = loadAvatarIds();
    private static final Set<Integer> SHOP_GOODS_IDS = loadIds("/native48-shop-goods-ids.txt", "商城商品");

    private Native48Compatibility() {}

    public static boolean supportsAvatar(int avatarId) {
        return AVATAR_IDS.contains(avatarId);
    }

    public static boolean supportsShopGoods(int goodsId) {
        return SHOP_GOODS_IDS.contains(goodsId);
    }

    private static Set<Integer> loadAvatarIds() {
        return loadIds("/native48-avatar-ids.txt", "角色");
    }

    private static Set<Integer> loadIds(String resourcePath, String contentName) {
        var stream = Native48Compatibility.class.getResourceAsStream(resourcePath);
        if (stream == null) {
            throw new ExceptionInInitializerError("缺少原生 4.8 " + contentName + "兼容清单");
        }

        var ids = new HashSet<Integer>();
        try (var reader =
                new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                var value = line.trim();
                if (value.isEmpty() || value.startsWith("#")) continue;
                ids.add(Integer.parseInt(value));
            }
        } catch (Exception exception) {
            throw new ExceptionInInitializerError(exception);
        }

        if (ids.isEmpty()) {
            throw new ExceptionInInitializerError("原生 4.8 " + contentName + "兼容清单为空");
        }
        return Collections.unmodifiableSet(ids);
    }
}
