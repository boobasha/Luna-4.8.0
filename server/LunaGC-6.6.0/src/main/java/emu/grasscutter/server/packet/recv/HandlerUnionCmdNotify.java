package emu.grasscutter.server.packet.recv;

import static emu.grasscutter.config.Configuration.*;

import emu.grasscutter.Grasscutter.ServerDebugMode;
import emu.grasscutter.game.entity.GameEntity;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.world.Position;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.Grasscutter;
import emu.grasscutter.net.proto.EntityMoveInfoOuterClass.EntityMoveInfo;
import emu.grasscutter.net.proto.MotionInfoOuterClass.MotionInfo;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.event.entity.EntityMoveEvent;
import emu.grasscutter.utils.Utils;
import emu.grasscutter.utils.Native48Codec;

@Opcodes(PacketOpcodes.UnionCmdNotify)
public class HandlerUnionCmdNotify extends PacketHandler {
    /** REL4.8 原生 CombatInvocationsNotify 的 CmdId。 */
    private static final int COMBAT_INVOCATIONS_NOTIFY_48 = 25474;

    /** 相邻协议版本中的 CombatTypeArgument.ENTITY_MOVE 数值保持一致。 */
    private static final int COMBAT_ARGUMENT_ENTITY_MOVE = 7;

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        for (var cmd : Native48Codec.decodeUnionCommands(payload)) {
            int cmdOpcode = cmd.opcode();
            byte[] cmdPayload = cmd.payload();
            // 角色移动包每帧都会到达，只保留 TRACE 级别的观测信息，避免刷满 INFO 日志。
            if (cmdOpcode == COMBAT_INVOCATIONS_NOTIFY_48) {
                Grasscutter.getLogger()
                        .trace("[4.8 union] CombatInvocationsNotify payloadBytes={}", cmdPayload.length);
            } else {
                Grasscutter.getLogger()
                        .trace(
                                "[4.8 union probe] opcode={} name={} payloadBytes={}",
                                cmdOpcode,
                                PacketOpcodesUtils.getOpcodeName(cmdOpcode),
                                cmdPayload.length);
            }

            // REL4.8 不使用 6.6 的 CombatInvokeEntry 线格式。外层是重复字段1，每个条目把
            // combat_data、forward_type 和 argument_type 分别放在字段9、12、14。若交给
            // 6.6 生成的解析器，会静默得到空调用列表，角色移动无法更新 Player.position。
            // 此处只原生解码外层包装；EntityMoveInfo 的字段布局仍兼容现有生成类。
            boolean handledNative48Combat = cmdOpcode == COMBAT_INVOCATIONS_NOTIFY_48;
            if (handledNative48Combat) {
                handleNative48EntityMoves(session, cmdPayload);
            }
            if (GAME_INFO.logPackets == ServerDebugMode.WHITELIST
                    && SERVER.debugWhitelist.contains(cmdOpcode)) {
                session.logPacket("RECV in Union", cmdOpcode, cmdPayload);
            } else if (GAME_INFO.logPackets == ServerDebugMode.BLACKLIST
                    && !SERVER.debugBlacklist.contains(cmdOpcode)) {
                session.logPacket("RECV in Union", cmdOpcode, cmdPayload);
            }

            // 上面已处理的 REL4.8 包装与 6.6 线格式不兼容，不能再交给生成类重复解析。
            if (!handledNative48Combat) {
                session
                        .getServer()
                        .getPacketHandler()
                        .handle(session, cmdOpcode, EMPTY_BYTE_ARRAY, cmdPayload);
            }
        }

        session.getPlayer().getCombatInvokeHandler().update(session.getPlayer());
        session.getPlayer().getAbilityInvokeHandler().update(session.getPlayer());

        while (!session.getPlayer().getAttackResults().isEmpty()) {
            session.getPlayer().getScene().handleAttack(session.getPlayer().getAttackResults().poll());
        }
    }

    private void handleNative48EntityMoves(GameSession session, byte[] payload) throws Exception {
        Player player = session.getPlayer();

        if (player == null || player.getScene() == null) {
            return;
        }

        for (var invoke : Native48Codec.decodeCombatInvocations(payload)) {
            // REL4.8 的字段14是 CombatTypeArgument，只有 ENTITY_MOVE 携带 EntityMoveInfo。
            if (invoke.argumentType() != COMBAT_ARGUMENT_ENTITY_MOVE || invoke.combatData().length == 0) {
                continue;
            }

            EntityMoveInfo moveInfo = EntityMoveInfo.parseFrom(invoke.combatData());
            GameEntity entity = player.getScene().getEntityById(moveInfo.getEntityId());
            if (entity == null || player.getSceneLoadState() == Player.SceneLoadState.LOADING) {
                continue;
            }

            MotionInfo motionInfo = moveInfo.getMotionInfo();
            EntityMoveEvent event =
                    new EntityMoveEvent(
                            entity,
                            new Position(motionInfo.getPos()),
                            new Position(motionInfo.getRot()),
                            motionInfo.getState());
            event.call();

            entity.move(event.getPosition(), event.getRotation());
            entity.setLastMoveSceneTimeMs(moveInfo.getSceneTime());
            entity.setLastMoveReliableSeq(moveInfo.getReliableSeq());
            entity.setMotionState(motionInfo.getState());

            // 保持与常规处理器相同的移动副作用（包括体力）；Player.onLogout() 会持久化
            // EntityAvatar.getPosition() 引用的最新 Player.position。
            player.getStaminaManager().handleCombatInvocationsNotify(session, moveInfo, entity);
        }
    }
}
