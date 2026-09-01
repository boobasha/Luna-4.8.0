package emu.grasscutter.utils;

import com.google.protobuf.CodedInputStream;
import com.google.protobuf.CodedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 已验证的 OSRELWin4.8 原生消息语义线路边界。
 *
 * <p>只有此适配器知晓反编译器生成的字段编号。游戏、处理器和数据包代码必须使用下方的
 * 具名记录，而不是生成的混淆消息类。
 */
public final class Native48Codec {
    private Native48Codec() {}

    public record PrivateChatRequest(int targetUid, String text, Integer icon) {
        public boolean hasText() {
            return text != null;
        }

        public boolean hasIcon() {
            return icon != null;
        }
    }

    public record UnionCommand(int opcode, byte[] payload) {}

    public record CombatInvocation(int argumentType, byte[] combatData) {}

    public record SetUpAvatarTeamRequest(
            List<Long> avatarGuids, long currentAvatarGuid, int teamId) {}

    public record WearEquipRequest(long avatarGuid, long equipGuid) {}

    public record ChangeAvatarRequest(long avatarGuid, int skillId) {}

    public record SetOpenStateRequest(int key, int value) {}

    public record DoGachaRequest(
            int times, String tag, int scheduleId, int gachaRandom, int gachaType) {}

    public record BuyGoodsRequest(int shopType, int buyCount, int goodsId) {}

    public record GetShopRequest(int shopType) {}

    public record UpdatePlayerShowAvatarListRequest(
            boolean showAvatar, List<Integer> avatarIds) {}

    public record UpdatePlayerShowNameCardListRequest(List<Integer> nameCardIds) {}

    /** 解码原生 4.8 角色展柜保存请求。重复字段同时接受打包和非打包编码。 */
    public static UpdatePlayerShowAvatarListRequest decodeUpdatePlayerShowAvatarListRequest(
            byte[] payload) throws IOException {
        var input = CodedInputStream.newInstance(payload);
        boolean showAvatar = false;
        var avatarIds = new ArrayList<Integer>();
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            switch (tag) {
                case 64 -> showAvatar = input.readBool(); // 字段 8
                case 120 -> avatarIds.add(input.readUInt32()); // 字段 15，非打包
                case 122 -> readPackedUInt32(input, avatarIds); // 字段 15，打包
                default -> {
                    if (!input.skipField(tag)) {
                        return new UpdatePlayerShowAvatarListRequest(
                                showAvatar, List.copyOf(avatarIds));
                    }
                }
            }
        }
        return new UpdatePlayerShowAvatarListRequest(showAvatar, List.copyOf(avatarIds));
    }

    /** 解码原生 4.8 名片展柜保存请求。重复字段同时接受打包和非打包编码。 */
    public static UpdatePlayerShowNameCardListRequest decodeUpdatePlayerShowNameCardListRequest(
            byte[] payload) throws IOException {
        var input = CodedInputStream.newInstance(payload);
        var nameCardIds = new ArrayList<Integer>();
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            if (tag == 32) nameCardIds.add(input.readUInt32()); // 字段 4，非打包
            else if (tag == 34) readPackedUInt32(input, nameCardIds); // 字段 4，打包
            else if (!input.skipField(tag)) break;
        }
        return new UpdatePlayerShowNameCardListRequest(List.copyOf(nameCardIds));
    }

    /** 解码原生 4.8 的祈愿请求，避免使用字段号不同的后续版本消息类。 */
    public static DoGachaRequest decodeDoGachaRequest(byte[] payload) throws IOException {
        var input = CodedInputStream.newInstance(payload);
        int times = 0;
        String requestTag = "";
        int scheduleId = 0;
        int gachaRandom = 0;
        int gachaType = 0;
        while (!input.isAtEnd()) {
            int wireTag = input.readTag();
            if (wireTag == 0) break;
            switch (wireTag) {
                case 32 -> gachaRandom = input.readUInt32(); // 字段 4
                case 82 -> requestTag = input.readStringRequireUtf8(); // 字段 10
                case 88 -> scheduleId = input.readUInt32(); // 字段 11
                case 96 -> times = input.readUInt32(); // 字段 12
                case 120 -> gachaType = input.readUInt32(); // 字段 15
                default -> {
                    if (!input.skipField(wireTag)) {
                        return new DoGachaRequest(
                                times, requestTag, scheduleId, gachaRandom, gachaType);
                    }
                }
            }
        }
        return new DoGachaRequest(times, requestTag, scheduleId, gachaRandom, gachaType);
    }

    public static BuyGoodsRequest decodeBuyGoodsRequest(byte[] payload) throws IOException {
        var input = CodedInputStream.newInstance(payload);
        byte[] goods = null;
        int shopType = 0;
        int buyCount = 0;
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            switch (tag) {
                case 42 -> goods = input.readByteArray();
                case 48 -> shopType = input.readUInt32();
                case 72 -> buyCount = input.readUInt32();
                default -> {
                    if (!input.skipField(tag)) {
                        return new BuyGoodsRequest(shopType, buyCount, decodeShopGoodsId(goods));
                    }
                }
            }
        }
        return new BuyGoodsRequest(shopType, buyCount, decodeShopGoodsId(goods));
    }

    /** 解码原生 4.8 GetShopReq；商城类型位于字段 8。 */
    public static GetShopRequest decodeGetShopRequest(byte[] payload) throws IOException {
        var input = CodedInputStream.newInstance(payload);
        int shopType = 0;
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            if (tag == 64) shopType = input.readUInt32();
            else if (!input.skipField(tag)) break;
        }
        return new GetShopRequest(shopType);
    }

    private static int decodeShopGoodsId(byte[] payload) throws IOException {
        if (payload == null) return 0;
        var input = CodedInputStream.newInstance(payload);
        int goodsId = 0;
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            if (tag == 72) goodsId = input.readUInt32();
            else if (!input.skipField(tag)) break;
        }
        return goodsId;
    }

    public static boolean decodeGetAllMailGifts(byte[] payload) throws IOException {
        var input = CodedInputStream.newInstance(payload);
        boolean gifts = false;
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            if (tag == 32) { // 字段 4，布尔值
                gifts = input.readBool();
            } else if (!input.skipField(tag)) {
                break;
            }
        }
        return gifts;
    }

    public static SetUpAvatarTeamRequest decodeSetUpAvatarTeamRequest(byte[] payload)
            throws IOException {
        var input = CodedInputStream.newInstance(payload);
        var avatarGuids = new ArrayList<Long>();
        long currentAvatarGuid = 0;
        int teamId = 0;
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            switch (tag) {
                case 48 -> avatarGuids.add(input.readUInt64()); // 字段 6
                case 50 -> { // 字段 6 的打包重复编码
                    int oldLimit = input.pushLimit(input.readRawVarint32());
                    while (input.getBytesUntilLimit() > 0) {
                        avatarGuids.add(input.readUInt64());
                    }
                    input.popLimit(oldLimit);
                }
                case 104 -> currentAvatarGuid = input.readUInt64(); // 字段 13
                case 112 -> teamId = input.readUInt32(); // 字段 14
                default -> {
                    if (!input.skipField(tag)) {
                        return new SetUpAvatarTeamRequest(
                                List.copyOf(avatarGuids), currentAvatarGuid, teamId);
                    }
                }
            }
        }
        return new SetUpAvatarTeamRequest(List.copyOf(avatarGuids), currentAvatarGuid, teamId);
    }

    public static WearEquipRequest decodeWearEquipRequest(byte[] payload) throws IOException {
        var input = CodedInputStream.newInstance(payload);
        long avatarGuid = 0;
        long equipGuid = 0;
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            if (tag == 48) avatarGuid = input.readUInt64(); // 字段 6
            else if (tag == 72) equipGuid = input.readUInt64(); // 字段 9
            else if (!input.skipField(tag)) break;
        }
        return new WearEquipRequest(avatarGuid, equipGuid);
    }

    public static ChangeAvatarRequest decodeChangeAvatarRequest(byte[] payload) throws IOException {
        var input = CodedInputStream.newInstance(payload);
        long avatarGuid = 0;
        int skillId = 0;
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            if (tag == 88) avatarGuid = input.readUInt64(); // 字段 11
            else if (tag == 96) skillId = input.readUInt32(); // 字段 12
            else if (!input.skipField(tag)) break;
        }
        return new ChangeAvatarRequest(avatarGuid, skillId);
    }

    public static SetOpenStateRequest decodeSetOpenStateRequest(byte[] payload) throws IOException {
        var input = CodedInputStream.newInstance(payload);
        int key = 0;
        int value = 0;
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            if (tag == 64) value = input.readUInt32(); // 字段 8
            else if (tag == 120) key = input.readUInt32(); // 字段 15
            else if (!input.skipField(tag)) break;
        }
        return new SetOpenStateRequest(key, value);
    }

    public static int decodePullPrivateChatTargetUid(byte[] payload) throws IOException {
        return readUInt32(payload, 2);
    }

    public static PrivateChatRequest decodePrivateChatRequest(byte[] payload) throws IOException {
        var input = CodedInputStream.newInstance(payload);
        int targetUid = 0;
        String text = null;
        Integer icon = null;
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            switch (tag) {
                case 26 -> { // 字段 3，字符串（oneof）
                    text = input.readStringRequireUtf8();
                    icon = null;
                }
                case 48 -> { // 字段 6，uint32（oneof）
                    icon = input.readUInt32();
                    text = null;
                }
                case 56 -> targetUid = input.readUInt32(); // 字段 7
                default -> {
                    if (!input.skipField(tag)) return new PrivateChatRequest(targetUid, text, icon);
                }
            }
        }
        return new PrivateChatRequest(targetUid, text, icon);
    }

    public static List<UnionCommand> decodeUnionCommands(byte[] payload) throws IOException {
        var input = CodedInputStream.newInstance(payload);
        var commands = new ArrayList<UnionCommand>();
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            if (tag == 58) { // 字段 7，重复的 UnionCmd
                byte[] entry = input.readByteArray();
                commands.add(decodeUnionCommand(entry));
            } else if (!input.skipField(tag)) {
                break;
            }
        }
        return commands;
    }

    private static UnionCommand decodeUnionCommand(byte[] payload) throws IOException {
        var input = CodedInputStream.newInstance(payload);
        int opcode = 0;
        byte[] body = new byte[0];
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            if (tag == 58) body = input.readByteArray(); // 字段 7
            else if (tag == 96) opcode = input.readUInt32(); // 字段 12
            else if (!input.skipField(tag)) break;
        }
        return new UnionCommand(opcode, body);
    }

    public static List<CombatInvocation> decodeCombatInvocations(byte[] payload)
            throws IOException {
        var input = CodedInputStream.newInstance(payload);
        var invokes = new ArrayList<CombatInvocation>();
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            if (tag == 10) { // 字段 1，重复的 CombatInvokeEntry
                invokes.add(decodeCombatInvocation(input.readByteArray()));
            } else if (!input.skipField(tag)) {
                break;
            }
        }
        return invokes;
    }

    private static CombatInvocation decodeCombatInvocation(byte[] payload) throws IOException {
        var input = CodedInputStream.newInstance(payload);
        int argumentType = 0;
        byte[] combatData = new byte[0];
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            if (tag == 74) combatData = input.readByteArray(); // 字段 9
            else if (tag == 112) argumentType = input.readEnum(); // 字段 14
            else if (!input.skipField(tag)) break;
        }
        return new CombatInvocation(argumentType, combatData);
    }

    public static byte[] encodePrivateChatNotify(
            int senderUid, int time, String text, Integer icon) {
        return encode(output -> {
            byte[] info = encode(inner -> {
                if (text != null) inner.writeString(688, text);
                else if (icon != null) inner.writeUInt32(768, icon);
                inner.writeUInt32(11, time);
                inner.writeUInt32(15, senderUid);
            });
            output.writeByteArray(13, info);
        });
    }

    public static byte[] encodeGetAllMailResult(
            boolean gifts, String transaction, List<byte[]> nativeMailPayloads) {
        return encode(output -> {
            output.writeBool(2, gifts);
            if (nativeMailPayloads != null) {
                for (var mail : nativeMailPayloads) output.writeByteArray(3, mail);
            }
            output.writeString(4, transaction);
            output.writeUInt32(7, 1);
            output.writeUInt32(12, 1);
        });
    }

    public static byte[] encodeSetUpAvatarTeamResponse(
            long currentAvatarGuid, int retcode, List<Long> avatarGuids, int teamId) {
        return encode(output -> {
            if (currentAvatarGuid != 0) output.writeUInt64(4, currentAvatarGuid);
            if (retcode != 0) output.writeInt32(5, retcode);
            if (avatarGuids != null) {
                for (long guid : avatarGuids) output.writeUInt64(6, guid);
            }
            if (teamId != 0) output.writeUInt32(10, teamId);
        });
    }

    public static byte[] encodeWearEquipResponse(
            long avatarGuid, long equipGuid, int retcode) {
        return encode(output -> {
            if (equipGuid != 0) output.writeUInt64(5, equipGuid);
            if (retcode != 0) output.writeInt32(8, retcode);
            if (avatarGuid != 0) output.writeUInt64(13, avatarGuid);
        });
    }

    private static int readUInt32(byte[] payload, int wantedField) throws IOException {
        var input = CodedInputStream.newInstance(payload);
        int result = 0;
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            if (tag == 0) break;
            if ((tag >>> 3) == wantedField && (tag & 7) == 0) result = input.readUInt32();
            else if (!input.skipField(tag)) break;
        }
        return result;
    }

    private static void readPackedUInt32(CodedInputStream input, List<Integer> values)
            throws IOException {
        int oldLimit = input.pushLimit(input.readRawVarint32());
        while (input.getBytesUntilLimit() > 0) {
            values.add(input.readUInt32());
        }
        input.popLimit(oldLimit);
    }

    private interface Encoder {
        void write(CodedOutputStream output) throws IOException;
    }

    private static byte[] encode(Encoder encoder) {
        try {
            var bytes = new ByteArrayOutputStream();
            var output = CodedOutputStream.newInstance(bytes);
            encoder.write(output);
            output.flush();
            return bytes.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to encode native 4.8 protobuf", exception);
        }
    }
}
