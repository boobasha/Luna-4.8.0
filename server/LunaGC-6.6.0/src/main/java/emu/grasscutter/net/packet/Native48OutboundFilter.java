package emu.grasscutter.net.packet;

import emu.grasscutter.Grasscutter;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** 阻止在线协议边界误发不安全的 6.6 数据包。 */
public final class Native48OutboundFilter {
    private Native48OutboundFilter() {}

    private static final Set<Integer> BLOCKED =
            Set.of(
                    1, // 占位或重复编号，不能作为原生 4.8 数据包使用
                    492, // 已观察到的 6.6 HomeBasicInfoNotify，4.8 中不存在该编号
                    1796, // 6.6 OpenStateUpdateNotify；原生 4.8 全量通知为 7645
                    1950, // 已观察到的 6.6 TeamHexenzirkelChangeNotify，4.8 中不存在该编号
                    2908, // 已观察到的 6.6 TeamMoonPhaseChangeNotify，4.8 中不存在该编号
                    4115, // 已观察到的 6.6 SceneDataNotify，4.8 中不存在该编号
                    4508, // 6.6 WorldDataNotify；4.8 中是无关的错误码响应
                    4735, // 已观察到的 6.6 HomeAvatarAllFinishRewardNotify，4.8 中不存在该编号
                    514, // 6.6 AvatarTeamAllDataNotify 会覆盖原生 4.8 角色状态
                    1256, // 6.6 AvatarTeamUpdateNotify 会覆盖原生 4.8 队伍状态
                    5005, // 6.6 ScenePlayerInfoNotify 尚未迁移到 4.8 线结构
                    5023, // 已观察到的 6.6 ScenePlayerLocationNotify；原生 4.8 为 29733
                    5650, // 已观察到的 6.6 HomeMarkPointNotify，4.8 中不存在该编号
                    7611, // 已观察到的 6.6 HostPlayerNotify；原生 4.8 为 28113
                    7724, // 已观察到的 6.6 SceneAreaWeatherNotify；原生 4.8 为 26774
                    7870, // 已观察到的 6.6 PlayerLevelRewardUpdateNotify，4.8 中不存在该编号
                    9048, // 已观察到的 6.6 GroupSuiteNotify，4.8 中不存在该编号
                    9527, // 已观察到的 6.6 家具布置通知，4.8 中不存在该编号
                    21412, // 已观察到的 6.6 ActivityScheduleInfoNotify，4.8 中不存在该编号
                    22166, // 6.6 SyncScenePlayTeamEntityNotify 尚未迁移到 4.8
                    24216, // 6.6 SyncTeamEntityNotify 尚未迁移到 4.8
                    25510, // 已观察到的 6.6 PlayerWorldSceneInfoListNotify；原生 4.8 为 3616
                    26209, // 6.6 WorldPlayerLocationNotify；4.8 中是客户端请求
                    26306, // 已观察到的 6.6 HomeAvatarTalkFinishInfoNotify，4.8 中不存在该编号
                    26668, // 已观察到的 6.6 WorldPlayerInfoNotify，4.8 中不存在该编号
                    28821, // 6.6 WindSeedType1Notify；4.8 中是无关的错误码响应
                    29133, // 已观察到的 6.6 PlayerHomeCompInfoNotify，4.8 中不存在该编号
                    29692 // 已观察到的 6.6 HomeAvatarRewardEventNotify，4.8 中不存在该编号
                    );

    private static final Set<Integer> REPORTED = ConcurrentHashMap.newKeySet();

    public static boolean allow(int opcode) {
        if (!BLOCKED.contains(opcode)) {
            return true;
        }
        if (REPORTED.add(opcode)) {
            Grasscutter.getLogger()
                    .warn(
                            "[4.8] blocked proven 6.6 cmd-id collision {} ({})",
                            PacketOpcodesUtils.getOpcodeName(opcode),
                            opcode);
        }
        return false;
    }
}
