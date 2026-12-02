package emu.grasscutter.utils;

import com.google.protobuf.InvalidProtocolBufferException;
import com.google.protobuf.UnknownFieldSet;
import emu.grasscutter.game.gacha.GachaBannerView;
import emu.grasscutter.net.proto.DoGachaRspOuterClass.DoGachaRsp;
import emu.grasscutter.net.proto.GachaItemOuterClass.GachaItem;
import emu.grasscutter.net.proto.GachaTransferItemOuterClass.GachaTransferItem;
import emu.grasscutter.net.proto.ItemParamOuterClass.ItemParam;
import emu.grasscutter.net.proto48.SceneEntityInfo;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;

/** 原生协议结构迁移期间使用的最小化、固定版 4.8 protobuf 线格式写入器。 */
public final class Native48Wire {
    private Native48Wire() {}

    /** 原生 4.8 角色展柜保存响应：角色列表=6、返回码=13、显示详情=15。 */
    public static byte[] updatePlayerShowAvatarListResponse(
            boolean showAvatar, Iterable<Integer> avatarIds, int retcode) {
        var out = new ByteArrayOutputStream();
        packedUInt32(out, 6, avatarIds);
        if (retcode != 0) uint(out, 13, retcode);
        if (showAvatar) uint(out, 15, 1);
        return out.toByteArray();
    }

    /** 原生 4.8 名片展柜保存响应：名片列表=10、返回码=15。 */
    public static byte[] updatePlayerShowNameCardListResponse(
            Iterable<Integer> nameCardIds, int retcode) {
        var out = new ByteArrayOutputStream();
        packedUInt32(out, 10, nameCardIds);
        if (retcode != 0) uint(out, 15, retcode);
        return out.toByteArray();
    }

    /**
     * 通过原生 4.8 描述符重新编码 AvatarInfo，并丢弃仅存在于后续协议版本中的字段。
     * 这里有意保持狭窄的迁移边界：调用方仍可使用领域模型，同时确保 6.6 专属线字段
     * 不会泄漏给 4.8 客户端。
     */
    public static byte[] avatarInfo48(byte[] legacyBytes) {
        try {
            var fields = UnknownFieldSet.parseFrom(legacyBytes);
            if (!hasNonZeroVarint(fields, 1) || !hasNonZeroVarint(fields, 2)) {
                throw new IllegalArgumentException(
                        "Native 4.8 AvatarInfo lost avatar_id/guid during translation");
            }
            return keepWireFields(fields, 31);
        } catch (InvalidProtocolBufferException e) {
            throw new IllegalArgumentException("Cannot translate AvatarInfo to native 4.8", e);
        }
    }

    /** 原生 4.8 AvatarAddNotify：角色资料字段 5，是否在队伍中字段 15。 */
    public static byte[] avatarAdd(byte[] avatarInfo, boolean inTeam) {
        var out = new ByteArrayOutputStream();
        if (avatarInfo != null && avatarInfo.length > 0) bytes(out, 5, avatarInfo);
        if (inTeam) uint(out, 15, 1);
        return out.toByteArray();
    }

    /**
     * 将已命名的领域对象显式重排为原生 4.8 卡池资料。
     *
     * <p>这里不能按字段范围透传，因为两个协议版本的字段号和字段类型均不同。主界面资源与抽取成本字段已经由
     * 4.8 客户端的响应处理器和界面消费者共同确认；其余尚未闭环的可选字段保持省略。
     */
    public static byte[] gachaInfo48(GachaBannerView source) {
        var out = new ByteArrayOutputStream();
        if (source == null) return out.toByteArray();

        uint(out, 1, source.endTime());
        uint(out, 3, source.beginTime());
        uint(out, 4, source.scheduleId());
        uint(out, 5, source.costItemId());
        string(out, 6, source.prefabPath());
        string(out, 7, source.recordUrl());
        uint(out, 8, source.gachaTimesLimit());
        string(out, 9, source.previewPrefabPath());
        string(out, 10, source.probabilityUrl());
        uint(out, 11, source.costItemNum());
        uint(out, 12, source.gachaType());
        uint(out, 13, source.tenCostItemNum());
        uint(out, 15, source.leftGachaTimes());

        if (source.newWish()) uint(out, 580, 1);
        source.displayUp5Items().forEach(itemId -> uint(out, 97, itemId));
        string(out, 296, source.titleTextmap());
        for (var upInfo : source.upInfos()) {
            bytes(out, 858, gachaUpInfo48(upInfo.itemIds(), upInfo.itemParentType()));
        }
        source.displayUp4Items().forEach(itemId -> uint(out, 1972, itemId));
        return out.toByteArray();
    }

    /** 原生 4.8 卡池概率提升资料：物品列表字段 10，父类型字段 15。 */
    private static byte[] gachaUpInfo48(Iterable<Integer> itemIds, int itemParentType) {
        var out = new ByteArrayOutputStream();
        if (itemIds != null) itemIds.forEach(itemId -> uint(out, 10, itemId));
        uint(out, 15, itemParentType);
        return out.toByteArray();
    }

    /** 原生 4.8 GetGachaInfoRsp：列表字段 2、每日次数字段 4、错误码字段 5、随机值字段 7。 */
    public static byte[] getGachaInfoResponse(
            Iterable<byte[]> gachaInfos, int gachaRandom, int dailyGachaTimes) {
        var out = new ByteArrayOutputStream();
        if (gachaInfos != null) {
            for (var gachaInfo : gachaInfos) bytes(out, 2, gachaInfo);
        }
        if (dailyGachaTimes != 0) uint(out, 4, dailyGachaTimes);
        if (gachaRandom != 0) uint(out, 7, gachaRandom);
        return out.toByteArray();
    }

    /** 将服务端抽卡结果重写为原生 4.8 DoGachaRsp。 */
    public static byte[] doGachaResponse48(DoGachaRsp source) {
        var out = new ByteArrayOutputStream();
        if (source == null) return out.toByteArray();

        uint(out, 1, source.getGachaScheduleId());
        uint(out, 2, source.getLeftGachaTimes());
        uint(out, 3, source.getNewGachaRandom());
        uint(out, 5, source.getGachaTimesLimit());
        uint(out, 7, source.getTenCostItemId());
        uint(out, 9, source.getGachaTimes());
        uint(out, 10, source.getCostItemId());
        uint(out, 11, source.getTenCostItemNum());
        for (var item : source.getGachaItemListList()) {
            bytes(out, 12, gachaItem48(item));
        }
        uint(out, 13, source.getCostItemNum());
        if (source.getRetcode() != 0) {
            uint(out, 14, Integer.toUnsignedLong(source.getRetcode()));
        }
        uint(out, 15, source.getGachaType());
        return out.toByteArray();
    }

    /** 原生 4.8 的单个祈愿结果。 */
    private static byte[] gachaItem48(GachaItem source) {
        var out = new ByteArrayOutputStream();
        if (source == null) return out.toByteArray();
        for (var token : source.getTokenItemListList()) {
            bytes(out, 5, itemParam48(token));
        }
        for (var transfer : source.getTransferItemsList()) {
            bytes(out, 7, gachaTransferItem48(transfer));
        }
        if (source.getIsGachaItemNew()) uint(out, 8, 1);
        if (source.hasGachaItem()) bytes(out, 13, itemParam48(source.getGachaItem()));
        if (source.getIsFlashCard()) uint(out, 14, 1);
        return out.toByteArray();
    }

    private static byte[] itemParam48(ItemParam source) {
        var out = new ByteArrayOutputStream();
        if (source == null) return out.toByteArray();
        uint(out, 1, source.getItemId());
        uint(out, 2, source.getCount());
        return out.toByteArray();
    }

    private static byte[] gachaTransferItem48(GachaTransferItem source) {
        var out = new ByteArrayOutputStream();
        if (source == null) return out.toByteArray();
        if (source.getIsTransferItemNew()) uint(out, 7, 1);
        if (source.hasItem()) bytes(out, 15, itemParam48(source.getItem()));
        return out.toByteArray();
    }

    /** 原生 4.8 ChangeAvatarRsp：错误码字段 4，技能字段 9，当前角色 GUID 字段 11。 */
    public static byte[] changeAvatarResponse(long currentAvatarGuid, int skillId, int retcode) {
        var out = new ByteArrayOutputStream();
        if (retcode != 0) uint(out, 4, Integer.toUnsignedLong(retcode));
        if (skillId != 0) uint(out, 9, skillId);
        if (currentAvatarGuid != 0) uint(out, 11, currentAvatarGuid);
        return out.toByteArray();
    }

    /** 通过原生 4.8 描述符重新编码 SceneAvatarInfo。 */
    public static byte[] sceneAvatarInfo48(byte[] legacyBytes) {
        try {
            return keepWireFields(UnknownFieldSet.parseFrom(legacyBytes), 23);
        } catch (InvalidProtocolBufferException e) {
            throw new IllegalArgumentException(
                    "Cannot translate SceneAvatarInfo to native 4.8", e);
        }
    }

    private static boolean hasNonZeroVarint(UnknownFieldSet fields, int fieldNumber) {
        var field = fields.asMap().get(fieldNumber);
        return field != null && field.getVarintList().stream().anyMatch(value -> value != 0);
    }

    private static byte[] keepWireFields(UnknownFieldSet fields, int maxFieldNumber) {
        var filtered = UnknownFieldSet.newBuilder();
        fields.asMap().forEach((number, value) -> {
            if (number >= 1 && number <= maxFieldNumber) {
                filtered.addField(number, value);
            }
        });
        return filtered.build().toByteArray();
    }

    /**
     * 通过原生 4.8 描述符重新编码 SceneEntityInfo。嵌套的角色载荷也会重新构建，
     * 因而后续版本字段无法残留在字段 10 中。
     */
    public static byte[] sceneEntityInfo48(byte[] legacyBytes) {
        try {
            var builder =
                    SceneEntityInfo.parseFrom(legacyBytes)
                            .toBuilder()
                            .setUnknownFields(UnknownFieldSet.getDefaultInstance());
            if (builder.hasAvatar()) {
                builder.setAvatar(
                        builder.getAvatar()
                                .toBuilder()
                                .setUnknownFields(UnknownFieldSet.getDefaultInstance())
                                .build());
            }
            var nativeInfo = builder.build();
            if (nativeInfo.getEntityId() == 0) {
                throw new IllegalArgumentException(
                        "Native 4.8 SceneEntityInfo lost entity_id during translation");
            }
            if (nativeInfo.hasAvatar()
                    && (nativeInfo.getAvatar().getField2() == 0
                            || nativeInfo.getAvatar().getField3() == 0)) {
                throw new IllegalArgumentException(
                        "Native 4.8 SceneAvatarInfo lost avatar_id/guid during translation");
            }
            if (nativeInfo.hasMonster() && nativeInfo.getMonster().getField1() == 0) {
                throw new IllegalArgumentException(
                        "Native 4.8 SceneMonsterInfo lost monster_id during translation");
            }
            return nativeInfo.toByteArray();
        } catch (InvalidProtocolBufferException e) {
            throw new IllegalArgumentException(
                    "Cannot translate SceneEntityInfo to native 4.8", e);
        }
    }

    private static void varint(ByteArrayOutputStream out, long value) {
        while (true) {
            if ((value & ~0x7fL) == 0) {
                out.write((int) value);
                return;
            }
            out.write(((int) value & 0x7f) | 0x80);
            value >>>= 7;
        }
    }

    private static void tag(ByteArrayOutputStream out, int field, int wireType) {
        varint(out, ((long) field << 3) | wireType);
    }

    private static void bytes(ByteArrayOutputStream out, int field, byte[] value) {
        tag(out, field, 2);
        varint(out, value.length);
        out.write(value, 0, value.length);
    }

    private static void string(ByteArrayOutputStream out, int field, String value) {
        bytes(out, field, value.getBytes(StandardCharsets.UTF_8));
    }

    private static void uint(ByteArrayOutputStream out, int field, long value) {
        tag(out, field, 0);
        varint(out, value);
    }

    private static void float32(ByteArrayOutputStream out, int field, float value) {
        tag(out, field, 5);
        int bits = Float.floatToRawIntBits(value);
        out.write(bits & 0xff);
        out.write((bits >>> 8) & 0xff);
        out.write((bits >>> 16) & 0xff);
        out.write((bits >>> 24) & 0xff);
    }

    private static byte[] vector(float x, float y, float z) {
        var out = new ByteArrayOutputStream();
        float32(out, 1, x);
        float32(out, 2, y);
        float32(out, 3, z);
        return out.toByteArray();
    }

    /** 原生 4.8 SetPlayerBirthdayRsp：birthday=3，retcode=7；生日内部 month=1、day=2。 */
    public static byte[] setPlayerBirthdayResponse(int month, int day, int retcode) {
        var out = new ByteArrayOutputStream();
        if (month > 0 && day > 0) {
            var birthday = new ByteArrayOutputStream();
            uint(birthday, 1, month);
            uint(birthday, 2, day);
            bytes(out, 3, birthday.toByteArray());
        }
        if (retcode != 0) {
            uint(out, 7, retcode);
        }
        return out.toByteArray();
    }

    /** 原生 4.8 PlayerStoreNotify：store_type=5，weight_limit=11，item_list=14。 */
    public static byte[] playerStore(Collection<byte[]> items, int weightLimit) {
        var out = new ByteArrayOutputStream();
        uint(out, 5, 1); // 背包类型
        if (weightLimit > 0) {
            uint(out, 11, weightLimit);
        }
        if (items != null) {
            items.forEach(item -> bytes(out, 14, item));
        }
        return out.toByteArray();
    }

    /** 原生 4.8 StoreItemChangeNotify：item_list=8，store_type=13。 */
    public static byte[] storeItemChange(Collection<byte[]> items) {
        var out = new ByteArrayOutputStream();
        if (items != null) {
            items.forEach(item -> bytes(out, 8, item));
        }
        uint(out, 13, 1); // 背包类型
        return out.toByteArray();
    }

    /**
     * 原生 4.8 GadgetInteractRsp：gadget_id=1，op_type=3，entity_id=6，
     * retcode=11，interact_type=14。
     */
    public static byte[] gadgetInteractRsp(
            int retcode, int gadgetId, int entityId, int opType, int interactType) {
        var out = new ByteArrayOutputStream();
        if (gadgetId != 0) {
            uint(out, 1, Integer.toUnsignedLong(gadgetId));
        }
        if (opType != 0) {
            uint(out, 3, Integer.toUnsignedLong(opType));
        }
        if (entityId != 0) {
            uint(out, 6, Integer.toUnsignedLong(entityId));
        }
        if (retcode != 0) {
            uint(out, 11, Integer.toUnsignedLong(retcode));
        }
        if (interactType != 0) {
            uint(out, 14, Integer.toUnsignedLong(interactType));
        }
        return out.toByteArray();
    }

    /**
     * 原生 4.8 AvatarEquipChangeNotify：reliquary=4，avatar_guid=6，item_id=9，
     * equip_guid=10，equip_type=12，weapon=14。
     */
    public static byte[] avatarEquipChange(
            long avatarGuid,
            int equipType,
            int itemId,
            long equipGuid,
            byte[] weapon,
            byte[] reliquary) {
        var out = new ByteArrayOutputStream();
        if (reliquary != null && reliquary.length > 0) {
            bytes(out, 4, reliquary);
        }
        uint(out, 6, avatarGuid);
        if (itemId > 0) {
            uint(out, 9, Integer.toUnsignedLong(itemId));
        }
        if (equipGuid > 0) {
            uint(out, 10, equipGuid);
        }
        if (equipType > 0) {
            uint(out, 12, Integer.toUnsignedLong(equipType));
        }
        if (weapon != null && weapon.length > 0) {
            bytes(out, 14, weapon);
        }
        return out.toByteArray();
    }

    /** 在指定的原生 4.8 字段中写入 protobuf map&lt;uint32,uint32&gt;。 */
    public static byte[] uint32Map(Map<Integer, Integer> values, int field) {
        var out = new ByteArrayOutputStream();
        if (values == null) {
            return out.toByteArray();
        }
        values.forEach(
                (key, value) -> {
                    var entry = new ByteArrayOutputStream();
                    uint(entry, 1, Integer.toUnsignedLong(key));
                    uint(entry, 2, Integer.toUnsignedLong(value));
                    bytes(out, field, entry.toByteArray());
                });
        return out.toByteArray();
    }

    /** 原生 4.8 PlayerLoginRsp：retcode=2（成功时的零值省略），target_uid=7。 */
    public static byte[] playerLoginRsp(int targetUid) {
        var out = new ByteArrayOutputStream();
        uint(out, 7, Integer.toUnsignedLong(targetUid));
        return out.toByteArray();
    }

    /** 原生 4.8 PlayerDataNotify：region=1，prop_map=2，nickname=5，time=7，first=8。 */
    public static byte[] playerData(
            String nickname,
            int regionId,
            long serverTime,
            boolean firstLoginToday,
            Map<Integer, Integer> properties) {
        var out = new ByteArrayOutputStream();
        uint(out, 1, regionId);
        if (properties != null) {
            properties.forEach(
                    (key, value) -> {
                        var prop = new ByteArrayOutputStream();
                        uint(prop, 1, key);
                        uint(prop, 2, value);
                        uint(prop, 4, value);

                        var entry = new ByteArrayOutputStream();
                        uint(entry, 1, key);
                        bytes(entry, 2, prop.toByteArray());
                        bytes(out, 2, entry.toByteArray());
                    });
        }
        string(out, 5, nickname);
        uint(out, 7, serverTime);
        if (firstLoginToday) {
            uint(out, 8, 1);
        }
        return out.toByteArray();
    }

    /** 原生 4.8 PlayerEnterSceneNotify 的必需字段。 */
    public static byte[] playerEnterScene(
            int sceneId,
            int targetUid,
            int token,
            int worldLevel,
            float x,
            float y,
            float z,
            String transaction,
            int enterType,
            int dungeonId) {
        var out = new ByteArrayOutputStream();
        uint(out, 1, targetUid);
        uint(out, 3, System.currentTimeMillis());
        uint(out, 4, sceneId);
        if (dungeonId > 0) {
            uint(out, 5, dungeonId);
        }
        uint(out, 9, enterType);
        uint(out, 11, token);
        uint(out, 12, worldLevel);
        bytes(out, 15, vector(x, y, z));
        string(out, 1859, transaction);
        return out.toByteArray();
    }

    /** 原生 4.8 EnterScenePeerNotify：scene=2，token=4，主机 peer=7，peer=15。 */
    public static byte[] enterScenePeer(long token, int peerId, int hostPeerId, int sceneId) {
        var out = new ByteArrayOutputStream();
        uint(out, 2, sceneId);
        uint(out, 4, token);
        uint(out, 7, hostPeerId);
        uint(out, 15, peerId);
        return out.toByteArray();
    }

    /** 原生 4.8 EnterSceneReadyRsp：retcode=3（零值省略），token=15。 */
    public static byte[] enterSceneReadyRsp(long token) {
        var out = new ByteArrayOutputStream();
        uint(out, 15, token);
        return out.toByteArray();
    }

    /** 原生 4.8 SceneInitFinishRsp：retcode=6（零值省略），token=11。 */
    public static byte[] sceneInitFinishRsp(long token) {
        var out = new ByteArrayOutputStream();
        uint(out, 11, token);
        return out.toByteArray();
    }

    /** 原生 4.8 EnterSceneDoneRsp：retcode=8（零值省略），token=10。 */
    public static byte[] enterSceneDoneRsp(long token) {
        var out = new ByteArrayOutputStream();
        uint(out, 10, token);
        return out.toByteArray();
    }

    /** 原生 4.8 PostEnterSceneRsp：token=10，retcode=13（零值省略）。 */
    public static byte[] postEnterSceneRsp(long token) {
        var out = new ByteArrayOutputStream();
        uint(out, 10, token);
        return out.toByteArray();
    }

    /** 原生 4.8 ServerTimeNotify：server_time=9。 */
    public static byte[] serverTime(long serverTime) {
        var out = new ByteArrayOutputStream();
        uint(out, 9, serverTime);
        return out.toByteArray();
    }

    /** 原生 4.8 PlayerPropNotify：prop_map=13，其中 PropValue(type=1, ival=2, val=4)。 */
    public static byte[] playerProp(int propertyId, long value) {
        var prop = new ByteArrayOutputStream();
        uint(prop, 1, propertyId);
        uint(prop, 2, value);
        uint(prop, 4, value);

        var entry = new ByteArrayOutputStream();
        uint(entry, 1, propertyId);
        bytes(entry, 2, prop.toByteArray());

        var out = new ByteArrayOutputStream();
        bytes(out, 13, entry.toByteArray());
        return out.toByteArray();
    }

    /** 原生 4.8 PingRsp（26637）：在字段 7 中回显 client_time。 */
    public static byte[] pingRsp(long clientTime) {
        var out = new ByteArrayOutputStream();
        if (clientTime > 0) {
            uint(out, 7, clientTime);
        }
        return out.toByteArray();
    }

    /** 原生 4.8 PathfindingEnterSceneRsp（6147），按共享混淆字段进行映射。 */
    public static byte[] pathfindingEnterSceneRsp(byte[] request) {
        var out = new ByteArrayOutputStream();
        int[][] fields = {{1, 7}, {8, 5}, {13, 8}, {6, 11}};
        for (var mapping : fields) {
            long value = readVarint(request, mapping[0]);
            if (value >= 0) {
                uint(out, mapping[1], value);
            }
        }
        return out.toByteArray();
    }

    /** 原生 4.8 AvatarDataNotify 外层布局。AvatarInfo 载荷在线格式上兼容。 */
    public static byte[] avatarData(
            Iterable<byte[]> avatarInfos, long selectedAvatarGuid, int currentTeamId) {
        return avatarData(avatarInfos, selectedAvatarGuid, currentTeamId, 0, null);
    }

    /**
     * 原生 4.8 AvatarDataNotify，附带已拥有皮肤列表。
     *
     * <p>字段 2=临时角色 GUID、8=备用队伍顺序（与 AvatarTeamAllDataNotify 同名字段已确认）；
     * 已拥有皮肤列表在 5/11/15 之一，由 costumeField 指定，0 表示不发送。
     */
    public static byte[] avatarData(
            Iterable<byte[]> avatarInfos,
            long selectedAvatarGuid,
            int currentTeamId,
            int costumeField,
            Iterable<Integer> ownedCostumes) {
        var out = new ByteArrayOutputStream();
        if (costumeField > 0) {
            packedUInt32(out, costumeField, ownedCostumes);
        }
        if (avatarInfos != null) {
            for (var info : avatarInfos) {
                bytes(out, 12, info);
            }
        }
        if (selectedAvatarGuid > 0) {
            uint(out, 6, selectedAvatarGuid);
        }
        if (currentTeamId > 0) {
            uint(out, 9, currentTeamId);
        }
        return out.toByteArray();
    }

    /** 原生 4.8 AvatarChangeCostumeRsp（28710）：avatar_guid=1，costume_id=4，retcode=5。 */
    public static byte[] avatarChangeCostumeRsp(long avatarGuid, int costumeId, int retcode) {
        var out = new ByteArrayOutputStream();
        if (avatarGuid > 0) uint(out, 1, avatarGuid);
        if (costumeId > 0) uint(out, 4, costumeId);
        if (retcode != 0) uint(out, 5, Integer.toUnsignedLong(retcode));
        return out.toByteArray();
    }

    /** 原生 4.8 角色换装通知：仅含一个 SceneEntityInfo（3396 为字段 3，20884 为字段 6）。 */
    public static byte[] avatarChangeCostumeNotify(int entityField, byte[] sceneEntityInfo48) {
        var out = new ByteArrayOutputStream();
        bytes(out, entityField, sceneEntityInfo48);
        return out.toByteArray();
    }

    /** 原生 4.8 AvatarTeam：team_name=7，avatar_guid_list=13。 */
    public static byte[] avatarTeam(String teamName, Iterable<Long> avatarGuids) {
        var out = new ByteArrayOutputStream();
        if (teamName != null && !teamName.isEmpty()) {
            bytes(out, 7, teamName.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        if (avatarGuids != null) {
            for (var guid : avatarGuids) {
                if (guid != null && guid > 0) uint(out, 13, guid);
            }
        }
        return out.toByteArray();
    }

    /** AvatarTeamAllDataNotify/AvatarTeamUpdateNotify 使用的原生 4.8 映射条目。 */
    private static byte[] avatarTeamMapEntry(int teamId, byte[] team) {
        var entry = new ByteArrayOutputStream();
        uint(entry, 1, teamId);
        bytes(entry, 2, team == null ? new byte[0] : team);
        return entry.toByteArray();
    }

    /** 原生 4.8 AvatarTeamAllDataNotify（4712）：映射=2，临时 GUID=4，备用顺序=8。 */
    public static byte[] avatarTeamAllData(
            java.util.Map<Integer, byte[]> teams,
            Iterable<Long> tempAvatarGuids,
            Iterable<Integer> backupTeamOrder) {
        var out = new ByteArrayOutputStream();
        if (teams != null) {
            teams.forEach((id, team) -> {
                if (id != null && id > 0) bytes(out, 2, avatarTeamMapEntry(id, team));
            });
        }
        if (tempAvatarGuids != null) {
            for (var guid : tempAvatarGuids) {
                if (guid != null && guid > 0) uint(out, 4, guid);
            }
        }
        if (backupTeamOrder != null) {
            for (var id : backupTeamOrder) {
                if (id != null && id > 0) uint(out, 8, id);
            }
        }
        return out.toByteArray();
    }

    /** 原生 4.8 AvatarTeamUpdateNotify（21521）：临时 GUID=3，映射=9。 */
    public static byte[] avatarTeamUpdate(
            java.util.Map<Integer, byte[]> teams, Iterable<Long> tempAvatarGuids) {
        var out = new ByteArrayOutputStream();
        if (tempAvatarGuids != null) {
            for (var guid : tempAvatarGuids) {
                if (guid != null && guid > 0) uint(out, 3, guid);
            }
        }
        if (teams != null) {
            teams.forEach((id, team) -> {
                if (id != null && id > 0) bytes(out, 9, avatarTeamMapEntry(id, team));
            });
        }
        return out.toByteArray();
    }

    /** 原生 4.8 SceneEntityAppearNotify：appear=4，entities=8，param=12。 */
    public static byte[] sceneEntityAppear(
            Iterable<byte[]> entityInfos, int visionType, int param) {
        var out = new ByteArrayOutputStream();
        uint(out, 4, visionType);
        if (entityInfos != null) {
            for (var entity : entityInfos) {
                bytes(out, 8, entity);
            }
        }
        if (param != 0) {
            uint(out, 12, param);
        }
        return out.toByteArray();
    }

    /** 原生 4.8 SceneTeamAvatar。核心嵌套消息保持与 4.8 兼容的布局。 */
    public static byte[] sceneTeamAvatar(
            byte[] avatarInfo,
            byte[] sceneEntityInfo,
            byte[] sceneAvatarInfo,
            byte[] abilityControlBlock,
            int entityId,
            int weaponEntityId,
            long weaponGuid,
            int sceneId,
            int playerUid,
            long avatarGuid,
            boolean currentAvatar) {
        var out = new ByteArrayOutputStream();
        if (avatarInfo != null && avatarInfo.length > 0) bytes(out, 1, avatarInfo);
        if (sceneEntityInfo != null && sceneEntityInfo.length > 0) bytes(out, 2, sceneEntityInfo);
        uint(out, 3, entityId);
        uint(out, 4, weaponEntityId);
        if (currentAvatar) {
            uint(out, 5, 1);
            // 经原生 4.8 实机验证，玩家条目需要同时写入两个布尔槽位。
            // 省略字段 7 会退化为 AvatarName / Lv00 / 00 HP，且不显示模型。
            uint(out, 7, 1);
        }
        uint(out, 8, weaponGuid);
        uint(out, 9, sceneId);
        bytes(out, 10, new byte[0]);
        uint(out, 11, playerUid);
        uint(out, 12, avatarGuid);
        bytes(out, 13, new byte[0]);
        if (sceneAvatarInfo != null && sceneAvatarInfo.length > 0) bytes(out, 14, sceneAvatarInfo);
        if (abilityControlBlock != null && abilityControlBlock.length > 0) {
            bytes(out, 15, abilityControlBlock);
        }
        if (currentAvatar) uint(out, 512, 1);
        return out.toByteArray();
    }

    /** 原生 4.8 SceneTeamUpdateNotify：avatars=8，is_in_mp=14。 */
    public static byte[] sceneTeamUpdate(Iterable<byte[]> avatars, boolean multiplayer) {
        var out = new ByteArrayOutputStream();
        if (avatars != null) {
            for (var avatar : avatars) bytes(out, 8, avatar);
        }
        if (multiplayer) uint(out, 14, 1);
        return out.toByteArray();
    }

    public static byte[] avatarEnterSceneInfo(
            long avatarGuid, int avatarEntityId, long weaponGuid, int weaponEntityId) {
        var out = new ByteArrayOutputStream();
        uint(out, 2, avatarEntityId);
        uint(out, 7, avatarGuid);
        uint(out, 8, weaponEntityId);
        if (weaponGuid > 0) {
            uint(out, 9, weaponGuid);
        }
        return out.toByteArray();
    }

    /** 最小化的原生 4.8 PlayerEnterSceneInfoNotify。 */
    public static byte[] playerEnterSceneInfo(
            Iterable<byte[]> avatarEntries, int currentAvatarEntityId, long token) {
        var out = new ByteArrayOutputStream();
        if (avatarEntries != null) {
            for (var entry : avatarEntries) {
                bytes(out, 2, entry);
            }
        }
        uint(out, 6, currentAvatarEntityId);
        uint(out, 8, token);
        return out.toByteArray();
    }

    /**
     * 原生 4.8 ScenePointUnlockNotify（CmdId 20231）：point_list=8，scene_id=9。
     *
     * <p>此字段并非根据后续版本生成类猜测得出。原生 4.8 的字段 8 与 GetScenePointRsp
     * 的完整点位列表语义一致；旧字段 2 表示取消隐藏列表，将新解锁点写入该字段只会隐藏
     * 或移除世界物件，不会登记解锁状态。
     *
     * <p>重复点位列表有意使用非打包 varint 写入。重复 uint32 字段同时接受打包与非打包编码，
     * 这样可使原生线格式边界不依赖生成的 6.6 协议结构。
     */
    public static byte[] scenePointUnlock(int sceneId, Iterable<Integer> pointIds) {
        var out = new ByteArrayOutputStream();
        if (pointIds != null) {
            for (var pointId : pointIds) {
                if (pointId != null && pointId > 0) {
                    uint(out, 8, pointId);
                }
            }
        }
        uint(out, 9, sceneId);
        return out.toByteArray();
    }

    /**
     * 原生 4.8 GetScenePointRsp（CmdId 8529）。
     *
     * <p>稳定的标量字段是 belong_uid=7 和 scene_id=12。旧版 4.8 运行时曾成功渲染地图，
     * 它在字段 4 和 11 中使用数据库保存的点位 ID。字段 1 有意留空，因为它是锁定点位组。
     * 此方法绝不虚构点位 ID，因此只映射玩家在数据库中持久化的状态。
     */
    public static byte[] getScenePointResponse(
            int sceneId, int belongUid, Iterable<Integer> unlockedPointIds) {
        return getScenePointResponse(sceneId, belongUid, unlockedPointIds, null, null);
    }

    /**
     * 同上，另外把已解锁但资源标记为 isModelHidden 的点写入 unhideFields 中的每个字段。
     * 4.8 中与 ScenePointUnlockNotify 共享混淆名的字段为 1/11/15（locked/unhide/hide 之一），
     * 15 已实测为 hide，故 unhide 候选为 1 或 11。
     */
    public static byte[] getScenePointResponse(
            int sceneId,
            int belongUid,
            Iterable<Integer> unlockedPointIds,
            Iterable<Integer> unhidePointIds,
            int[] unhideFields) {
        var out = new ByteArrayOutputStream();
        if (unhidePointIds != null && unhideFields != null) {
            for (int field : unhideFields) {
                if (field <= 0) continue;
                for (var pointId : unhidePointIds) {
                    if (pointId != null && pointId > 0) {
                        uint(out, field, pointId);
                    }
                }
            }
        }
        if (belongUid > 0) {
            uint(out, 7, belongUid);
        }
        if (sceneId > 0) {
            uint(out, 12, sceneId);
        }
        if (unlockedPointIds != null) {
            for (var pointId : unlockedPointIds) {
                if (pointId == null || pointId <= 0) {
                    continue;
                }
                // 4 = 已解锁/区域一次性组；11 = 完整点位列表。
                uint(out, 4, pointId);
                uint(out, 11, pointId);
            }
        }
        return out.toByteArray();
    }

    private static void packedUInt32(
            ByteArrayOutputStream out, int field, Iterable<Integer> values) {
        if (values == null) {
            return;
        }
        var packed = new ByteArrayOutputStream();
        for (var value : values) {
            if (value != null && value > 0) {
                varint(packed, Integer.toUnsignedLong(value));
            }
        }
        if (packed.size() > 0) {
            bytes(out, field, packed.toByteArray());
        }
    }

    /** 原生 4.8 MailChangeNotify：邮件列表=1，删除邮件 ID 列表=6。 */
    public static byte[] mailChange(
            Collection<byte[]> mailDataList, Collection<Integer> deletedMailIds) {
        var out = new ByteArrayOutputStream();
        if (mailDataList != null) {
            mailDataList.forEach(mailData -> bytes(out, 1, mailData));
        }
        packedUInt32(out, 6, deletedMailIds);
        return out.toByteArray();
    }

    /** 原生 4.8 ItemParam：物品 ID=1，数量=2。 */
    public static byte[] itemParam(int itemId, int count) {
        var out = new ByteArrayOutputStream();
        uint(out, 1, itemId);
        uint(out, 2, count);
        return out.toByteArray();
    }

    /** 原生 4.8 ShopGoods，仅写入已经由字段符号确认的商品字段。 */
    public static byte[] shopGoods(
            int goodsId,
            int buyLimit,
            byte[] goodsItem,
            int boughtNum,
            int beginTime,
            int endTime,
            int scoin,
            int hcoin,
            int mcoin,
            int minLevel,
            int nextRefreshTime,
            Collection<byte[]> costItems,
            Collection<Integer> preGoodsIds) {
        var out = new ByteArrayOutputStream();
        uint(out, 1, scoin);
        uint(out, 2, minLevel);
        uint(out, 3, nextRefreshTime);
        packedUInt32(out, 5, preGoodsIds);
        if (goodsItem != null) {
            bytes(out, 6, goodsItem);
        }
        uint(out, 7, beginTime);
        uint(out, 8, endTime);
        uint(out, 9, goodsId);
        if (costItems != null) {
            costItems.forEach(item -> bytes(out, 10, item));
        }
        uint(out, 11, buyLimit);
        uint(out, 12, boughtNum);
        uint(out, 13, hcoin);
        uint(out, 14, mcoin);
        return out.toByteArray();
    }

    /** 原生 4.8 ShopCardProduct，用于推荐页中的月卡商品。 */
    public static byte[] shopCardProduct(
            String productId,
            String priceTier,
            int mcoinBase,
            int hcoinPerDay,
            int days,
            int remainRewardDays,
            int cardProductType) {
        var out = new ByteArrayOutputStream();
        string(out, 1, productId);
        string(out, 2, priceTier);
        uint(out, 3, mcoinBase);
        uint(out, 4, hcoinPerDay);
        uint(out, 5, days);
        uint(out, 6, remainRewardDays);
        uint(out, 7, cardProductType);
        return out.toByteArray();
    }

    public static byte[] buyGoodsResponse(
            int shopType, int buyCount, byte[] goods, int retcode) {
        var out = new ByteArrayOutputStream();
        if (goods != null && goods.length > 0) {
            bytes(out, 5, goods);
        }
        if (shopType > 0) {
            uint(out, 7, shopType);
        }
        if (buyCount > 0) {
            uint(out, 8, buyCount);
        }
        if (goods != null && goods.length > 0) {
            bytes(out, 10, goods);
        }
        if (retcode != 0) {
            uint(out, 13, retcode);
        }
        return out.toByteArray();
    }

    /** 原生 4.8 GetShopRsp：Shop 位于字段 13；商城类型位于字段 7，商品列表位于字段 14。 */
    public static byte[] getShopResponse(
            int shopType,
            Collection<byte[]> goodsList,
            Collection<byte[]> cardProductList) {
        var shop = new ByteArrayOutputStream();
        // 4.8 客户端用字段 7 查找商城上下文；字段 3 是城市 ID，不能写入商城类型。
        uint(shop, 2, 10);
        uint(shop, 3, 1);
        if (cardProductList != null) {
            cardProductList.forEach(product -> bytes(shop, 6, product));
        }
        uint(shop, 7, shopType);
        if (goodsList != null) {
            goodsList.forEach(goods -> bytes(shop, 14, goods));
        }
        var out = new ByteArrayOutputStream();
        bytes(out, 13, shop.toByteArray());
        return out.toByteArray();
    }

    /** 原生 4.8 GetShopmallDataRsp：返回码位于字段 2，商城类型列表位于字段 13。 */
    public static byte[] getShopmallDataResponse(Collection<Integer> shopTypes) {
        var out = new ByteArrayOutputStream();
        packedUInt32(out, 13, shopTypes);
        return out.toByteArray();
    }

    /**
     * 原生 4.8 GetSceneAreaRsp（22550）：area_id_list=3，scene_id=7，
     * retcode=10，city_info_list=12。CityInfo 使用 level=5 和 city_id=6。
     */
    public static byte[] getSceneAreaResponse(
            int sceneId, Iterable<Integer> areaIds, int maxCity) {
        var out = new ByteArrayOutputStream();
        if (sceneId > 0) {
            uint(out, 7, sceneId);
        }
        packedUInt32(out, 3, areaIds);
        for (int cityId = 1; cityId <= maxCity; cityId++) {
            var city = new ByteArrayOutputStream();
            uint(city, 5, 1);
            uint(city, 6, cityId);
            bytes(out, 12, city.toByteArray());
        }
        return out.toByteArray();
    }

    /**
     * 原生 4.8 MapAreaInfo：map_area_id=1，is_open=2。
     * GetMapAreaRsp（21542）：map_area_info_list=1，retcode=12；
     * MapAreaChangeNotify（24143）：map_area_info_list=4。
     * 两者元素类型相同（COOMJGDIHCI），字段名混淆值相同。
     */
    private static byte[] mapAreaInfo(int mapAreaId, boolean isOpen) {
        var info = new ByteArrayOutputStream();
        uint(info, 1, mapAreaId);
        if (isOpen) {
            uint(info, 2, 1);
        }
        return info.toByteArray();
    }

    public static byte[] mapAreaChange(Iterable<Integer> openMapAreaIds) {
        var out = new ByteArrayOutputStream();
        for (var id : openMapAreaIds) {
            if (id != null && id > 0) {
                bytes(out, 4, mapAreaInfo(id, true));
            }
        }
        return out.toByteArray();
    }

    public static byte[] getMapAreaResponse(Iterable<Integer> openMapAreaIds) {
        var out = new ByteArrayOutputStream();
        for (var id : openMapAreaIds) {
            if (id != null && id > 0) {
                bytes(out, 1, mapAreaInfo(id, true));
            }
        }
        return out.toByteArray();
    }

    /** 原生 4.8 SceneTransToPointRsp（27181）：scene=12，retcode=13，point=14。 */
    public static byte[] sceneTransToPointResponse(int sceneId, int pointId, int retcode) {
        var out = new ByteArrayOutputStream();
        if (sceneId > 0) {
            uint(out, 12, sceneId);
        }
        if (retcode != 0) {
            uint(out, 13, retcode);
        }
        if (pointId > 0) {
            uint(out, 14, pointId);
        }
        return out.toByteArray();
    }

    /**
     * 原生 4.8 PlayerWorldSceneInfoListNotify（3616）：info_list=14。
     * PlayerWorldSceneInfo 使用 scene_tag_id_list=6、scene_id=7 和 map_layer_info=15。
     */
    public static byte[] playerWorldSceneInfoList(
            Iterable<Integer> sceneIds,
            Map<Integer, ? extends Iterable<Integer>> sceneTags,
            Iterable<Integer> mapLayerIds,
            Iterable<Integer> mapLayerFloorIds,
            Iterable<Integer> mapLayerGroupIds) {
        var out = new ByteArrayOutputStream();
        var scenes = new java.util.TreeSet<Integer>();
        if (sceneIds != null) {
            sceneIds.forEach(scenes::add);
        }
        var layers = new java.util.TreeSet<Integer>();
        if (mapLayerIds != null) mapLayerIds.forEach(layers::add);
        if (mapLayerFloorIds != null) mapLayerFloorIds.forEach(layers::add);
        if (mapLayerGroupIds != null) mapLayerGroupIds.forEach(layers::add);

        for (var sceneId : scenes) {
            if (sceneId == null || sceneId <= 0) continue;
            var info = new ByteArrayOutputStream();
            uint(info, 7, sceneId);
            packedUInt32(info, 6, sceneTags == null ? null : sceneTags.get(sceneId));
            if ((sceneId == 3 || sceneId == 100) && !layers.isEmpty()) {
                var layer = new ByteArrayOutputStream();
                packedUInt32(layer, 4, layers);
                packedUInt32(layer, 6, layers);
                packedUInt32(layer, 14, layers);
                bytes(info, 15, layer.toByteArray());
            }
            bytes(out, 14, info.toByteArray());
        }
        return out.toByteArray();
    }

    /** 在不依赖特定版本生成类的情况下读取一个 protobuf varint 字段。 */
    public static long readVarint(byte[] data, int wantedField) {
        int offset = 0;
        while (offset < data.length) {
            long tagValue = 0;
            int shift = 0;
            while (offset < data.length) {
                int b = data[offset++] & 0xff;
                tagValue |= (long) (b & 0x7f) << shift;
                if ((b & 0x80) == 0) {
                    break;
                }
                shift += 7;
                if (shift > 63) {
                    return -1;
                }
            }
            int field = (int) (tagValue >>> 3);
            int wireType = (int) (tagValue & 7);
            switch (wireType) {
                case 0 -> {
                    long value = 0;
                    shift = 0;
                    while (offset < data.length) {
                        int b = data[offset++] & 0xff;
                        value |= (long) (b & 0x7f) << shift;
                        if ((b & 0x80) == 0) {
                            break;
                        }
                        shift += 7;
                        if (shift > 63) {
                            return -1;
                        }
                    }
                    if (field == wantedField) {
                        return value;
                    }
                }
                case 1 -> offset += 8;
                case 5 -> offset += 4;
                case 2 -> {
                    long length = 0;
                    shift = 0;
                    while (offset < data.length) {
                        int b = data[offset++] & 0xff;
                        length |= (long) (b & 0x7f) << shift;
                        if ((b & 0x80) == 0) {
                            break;
                        }
                        shift += 7;
                        if (shift > 63) {
                            return -1;
                        }
                    }
                    if (length < 0 || length > Integer.MAX_VALUE) {
                        return -1;
                    }
                    offset += (int) length;
                }
                default -> {
                    return -1;
                }
            }
            if (offset < 0 || offset > data.length) {
                return -1;
            }
        }
        return -1;
    }

    /** 在不依赖特定版本生成类的情况下读取一个长度分隔的 protobuf 字段。 */
    public static byte[] readBytes(byte[] data, int wantedField) {
        try {
            var input = com.google.protobuf.CodedInputStream.newInstance(data);
            while (!input.isAtEnd()) {
                int tag = input.readTag();
                if (tag == 0) break;
                if ((tag >>> 3) == wantedField && (tag & 7) == 2) {
                    return input.readByteArray();
                }
                if (!input.skipField(tag)) break;
            }
        } catch (java.io.IOException ignored) {
        }
        return new byte[0];
    }

    /**
     * 原生 4.8 EvtAvatarLockChairRsp（7635）：entity_id=2，position=12，chair_id=13。
     * 成功 retcode 使用 protobuf 省略的零默认值。此处方向字段同样可选。
     */
    public static byte[] evtAvatarLockChairResponse(
            int entityId, long chairId, byte[] position) {
        var out = new ByteArrayOutputStream();
        if (entityId > 0) uint(out, 2, entityId);
        if (position != null && position.length > 0) bytes(out, 12, position);
        if (chairId > 0) uint(out, 13, chairId);
        return out.toByteArray();
    }

    /** 原生 REL4.8 SetPlayerSignatureRsp（7425）：签名为字段 7，retcode 为字段 14。 */
    public static byte[] setPlayerSignatureResponse(String signature) {
        var out = new ByteArrayOutputStream();
        string(out, 7, signature == null ? "" : signature);
        // 成功时 retcode 字段 14 为零，因此 protobuf 会将其省略。
        return out.toByteArray();
    }
}
