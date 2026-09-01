package emu.grasscutter.server.game;

import com.google.protobuf.CodedInputStream;
import com.google.protobuf.WireFormat;
import static emu.grasscutter.config.Configuration.GAME_OPTIONS;
import emu.grasscutter.GameConstants;
import emu.grasscutter.Grasscutter;
import emu.grasscutter.data.GameData;
import emu.grasscutter.database.DatabaseHelper;
import emu.grasscutter.game.avatar.Avatar;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.proto.PacketHeadOuterClass.PacketHead;
import emu.grasscutter.server.game.GameSession.SessionState;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.StringJoiner;

/**
 * 原生 4.8 首次登录流程边界。
 *
 * <p>DoSetPlayerBornDataNotify 与 SetPlayerBornDataReq 已由实机确认。SetPlayerBornDataRsp 由客户端
 * 响应处理器的非法昵称错误分支与出生界面事件订阅交叉确认。
 */
public final class Native48BornFlowProbe {
    /** 实机确认的原生 4.8 DoSetPlayerBornDataNotify。 */
    private static final int BORN_NOTIFY_OPCODE = 8507;

    /** 实机确认的原生 4.8 SetPlayerBornDataReq。 */
    private static final int BORN_REQUEST_OPCODE = 21448;

    /** 静态业务链确认的原生 4.8 SetPlayerBornDataRsp。 */
    private static final int BORN_RESPONSE_OPCODE = 24942;

    private Native48BornFlowProbe() {}

    public static void begin(GameSession session) {
        session.setState(SessionState.PICKING_CHARACTER);

        var player = session.getPlayer();
        int uid = player != null ? player.getUid() : 0;
        session.send(new BasePacket(BORN_NOTIFY_OPCODE));
        Grasscutter.getLogger()
                .info(
                        "[4.8 born] uid={} entered PICKING_CHARACTER; sent confirmed "
                                + "DoSetPlayerBornDataNotify opcode={}.",
                        uid,
                        BORN_NOTIFY_OPCODE);
    }

    /**
     * 处理空角色账号等待选角时收到的原生 4.8 数据包。如果数据包属于该状态并已被消费，则返回 true。
     */
    public static boolean observeUnhandled(
            GameSession session, int opcode, byte[] header, byte[] payload) {
        if (session == null) {
            return false;
        }

        if (session.getState() == SessionState.CREATING_CHARACTER) {
            return true;
        }

        if (session.getState() != SessionState.PICKING_CHARACTER) {
            return false;
        }

        var player = session.getPlayer();
        if (player == null || player.getAvatars().getAvatarCount() != 0) {
            Grasscutter.getLogger()
                    .warn(
                            "[4.8 born probe] refusing packet observation in inconsistent state: "
                                    + "opcode={}, playerPresent={}, avatarCount={}",
                            opcode & 0xffff,
                            player != null,
                            player != null ? player.getAvatars().getAvatarCount() : -1);
            return true;
        }

        int unsignedOpcode = opcode & 0xffff;
        if (unsignedOpcode == BORN_REQUEST_OPCODE) {
            createCharacter(session, header, payload);
            return true;
        }

        WireObservation observation = inspect(payload);
        Grasscutter.getLogger()
                .info(
                        "[4.8 born probe] C2S uid={}, opcode={}, headerLength={}, payloadLength={}, "
                                + "wireFields={}",
                        player.getUid(),
                        unsignedOpcode,
                        header != null ? header.length : 0,
                        payload != null ? payload.length : 0,
                        observation.summary());

        return true;
    }

    private static void createCharacter(GameSession session, byte[] header, byte[] payload) {
        BornRequest request = parseBornRequest(payload);
        int clientSequence = parseClientSequence(header);
        if (!request.valid() || clientSequence <= 0) {
            Grasscutter.getLogger()
                    .warn(
                            "[4.8 born] rejected malformed SetPlayerBornDataReq for uid={}; clientSeq={}",
                            uid(session),
                            clientSequence);
            return;
        }

        var player = session.getPlayer();
        int avatarId = request.avatarId();
        int skillDepotId =
                avatarId == GameConstants.MAIN_CHARACTER_MALE ? 504 : 704;
        var avatarData = GameData.getAvatarDataMap().get(avatarId);
        var skillDepot = GameData.getAvatarSkillDepotDataMap().get(skillDepotId);
        var weaponData =
                avatarData != null
                        ? GameData.getItemDataMap().get(avatarData.getInitialWeapon())
                        : null;

        if (player == null
                || session.getAccount() == null
                || avatarData == null
                || weaponData == null
                || (!GAME_OPTIONS.questing.enabled && skillDepot == null)
                || player.getWorld() != null
                || player.hasSentLoginPackets()) {
            Grasscutter.getLogger()
                    .error("[4.8 born] preflight failed for uid={}; session will close", uid(session));
            session.close();
            return;
        }

        try {
            synchronized (player) {
                if (session.getState() != SessionState.PICKING_CHARACTER
                        || player.getAvatars().getAvatarCount() != 0
                        || player.getWorld() != null
                        || player.hasSentLoginPackets()) {
                    return;
                }

                session.setState(SessionState.CREATING_CHARACTER);
                Avatar mainCharacter = new Avatar(avatarId);
                if (!GAME_OPTIONS.questing.enabled) {
                    mainCharacter.setSkillDepotData(skillDepot);
                }

                if (!player.getAvatars().addAvatar(mainCharacter)) {
                    throw new IllegalStateException("avatar storage rejected initial avatar");
                }
                player.getAvatars().addStartingWeapon(mainCharacter);
                if (mainCharacter.getWeapon() == null) {
                    throw new IllegalStateException("initial weapon was not equipped");
                }

                mainCharacter.recalcStats();
                player.setNickname(request.nickname());
                player.setMainCharacterId(avatarId);
                player.setHeadImage(avatarId);
                var team = player.getTeamManager().getCurrentSinglePlayerTeamInfo();
                if (team == null || !team.addAvatar(mainCharacter)) {
                    throw new IllegalStateException("initial team rejected main character");
                }

                DatabaseHelper.saveBornData(player, mainCharacter, mainCharacter.getWeapon());
            }

            // 角色数据确认落库后立即结束命名界面的等待，再执行耗时较长的登录初始化。
            session.send(new BasePacket(BORN_RESPONSE_OPCODE, clientSequence));
            player.onLogin();
            session.send(new emu.grasscutter.server.packet.send.PacketOpenStateUpdateNotify(player));
            Grasscutter.getLogger()
                    .info(
                            "[4.8 born] uid={} 创建角色并完成登录；已发送 "
                                    + "SetPlayerBornDataRsp opcode={}，clientSeq={}",
                            player.getUid(),
                            BORN_RESPONSE_OPCODE,
                            clientSequence);
            return;
        } catch (Throwable throwable) {
            Grasscutter.getLogger()
                    .error(
                            "[4.8 born] character creation failed for uid={}; closing session to prevent retry",
                            player.getUid(),
                            throwable);
            session.close();
        }
    }

    private static BornRequest parseBornRequest(byte[] payload) {
        if (payload == null || payload.length == 0 || payload.length > 128) {
            return BornRequest.invalid();
        }

        String nickname = null;
        int avatarId = 0;
        boolean sawNickname = false;
        boolean sawAvatar = false;
        try {
            CodedInputStream input = CodedInputStream.newInstance(payload);
            while (!input.isAtEnd()) {
                int tag = input.readTag();
                if (tag == 0) {
                    break;
                }
                int field = WireFormat.getTagFieldNumber(tag);
                int wireType = WireFormat.getTagWireType(tag);
                if (field == 2) {
                    if (sawNickname || wireType != WireFormat.WIRETYPE_LENGTH_DELIMITED) {
                        return BornRequest.invalid();
                    }
                    sawNickname = true;
                    nickname = strictUtf8(input.readByteArray());
                } else if (field == 9) {
                    if (sawAvatar || wireType != WireFormat.WIRETYPE_VARINT) {
                        return BornRequest.invalid();
                    }
                    sawAvatar = true;
                    avatarId = input.readUInt32();
                } else if (!input.skipField(tag)) {
                    return BornRequest.invalid();
                }
            }
        } catch (Exception ignored) {
            return BornRequest.invalid();
        }

        if (nickname == null) {
            return BornRequest.invalid();
        }
        nickname = nickname.trim();
        int nicknameLength = nickname.codePointCount(0, nickname.length());
        boolean validAvatar =
                avatarId == GameConstants.MAIN_CHARACTER_MALE
                        || avatarId == GameConstants.MAIN_CHARACTER_FEMALE;
        boolean validNickname =
                nicknameLength >= 1
                        && nicknameLength <= 14
                        && nickname.codePoints().noneMatch(Character::isISOControl);
        return sawNickname && sawAvatar && validAvatar && validNickname
                ? new BornRequest(true, nickname, avatarId)
                : BornRequest.invalid();
    }

    private static int parseClientSequence(byte[] header) {
        if (header == null || header.length == 0 || header.length > 64) {
            return -1;
        }
        try {
            return PacketHead.parseFrom(header).getClientSequenceId();
        } catch (Exception ignored) {
            return -1;
        }
    }

    private static int uid(GameSession session) {
        return session != null && session.getPlayer() != null ? session.getPlayer().getUid() : 0;
    }

    private static WireObservation inspect(byte[] payload) {
        if (payload == null || payload.length == 0) {
            return new WireObservation("[]", null, 0);
        }
        if (payload.length > 4096) {
            return new WireObservation("[not-decoded:payload-too-large]", null, 0);
        }

        StringJoiner fields = new StringJoiner(", ", "[", "]");
        String nickname = null;
        long avatarId = 0;
        int fieldCount = 0;

        try {
            CodedInputStream input = CodedInputStream.newInstance(payload);
            while (!input.isAtEnd() && fieldCount++ < 64) {
                int tag = input.readTag();
                if (tag == 0) {
                    break;
                }
                int fieldNumber = WireFormat.getTagFieldNumber(tag);
                int wireType = WireFormat.getTagWireType(tag);

                switch (wireType) {
                    case WireFormat.WIRETYPE_VARINT -> {
                        long value = input.readUInt64();
                        fields.add("f" + fieldNumber + "=varint:" + Long.toUnsignedString(value));
                        if (fieldNumber == 9) {
                            avatarId = value;
                        }
                    }
                    case WireFormat.WIRETYPE_FIXED64 -> {
                        input.readFixed64();
                        fields.add("f" + fieldNumber + "=fixed64");
                    }
                    case WireFormat.WIRETYPE_LENGTH_DELIMITED -> {
                        byte[] value = input.readByteArray();
                        fields.add("f" + fieldNumber + "=bytes(" + value.length + ")");
                        if (fieldNumber == 2) {
                            nickname = strictUtf8(value);
                        }
                    }
                    case WireFormat.WIRETYPE_FIXED32 -> {
                        input.readFixed32();
                        fields.add("f" + fieldNumber + "=fixed32");
                    }
                    default -> {
                        fields.add("f" + fieldNumber + "=wireType:" + wireType);
                        if (!input.skipField(tag)) {
                            return new WireObservation(fields.toString(), nickname, avatarId);
                        }
                    }
                }
            }
        } catch (Exception exception) {
            fields.add("decodeError:" + exception.getClass().getSimpleName());
        }
        return new WireObservation(fields.toString(), nickname, avatarId);
    }

    private static String strictUtf8(byte[] value) {
        try {
            return StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(value))
                    .toString();
        } catch (Exception ignored) {
            return null;
        }
    }

    private record WireObservation(String summary, String nickname, long avatarId) {}

    private record BornRequest(boolean valid, String nickname, int avatarId) {
        private static BornRequest invalid() {
            return new BornRequest(false, null, 0);
        }
    }
}
