package emu.grasscutter.game.player;

import static emu.grasscutter.config.Configuration.GAME_OPTIONS;
import static emu.grasscutter.scripts.constants.EventType.EVENT_UNLOCK_TRANS_POINT;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.ScenePointEntry;
import emu.grasscutter.data.excels.OpenStateData;
import emu.grasscutter.data.excels.OpenStateData.OpenStateCondType;
import emu.grasscutter.game.props.ActionReason;
import emu.grasscutter.game.quest.enums.*;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.scripts.data.ScriptArgs;
import emu.grasscutter.server.packet.send.*;
import emu.grasscutter.utils.Native48OpenStates;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

// @Entity
public final class PlayerProgressManager extends BasePlayerDataManager {
    /******************************************************************************************************************
     ******************************************************************************************************************
     * OPEN STATES
     ******************************************************************************************************************
     *****************************************************************************************************************/

    // 无论条件是否满足，下列开放状态都不能自动开启。
    public static final Set<Integer> BLACKLIST_OPEN_STATES =
            Set.of(
                    48 // 全局区域限制必须由完整任务流程管理，当前不能自动开启。
                    );

    public static final Set<Integer> IGNORED_OPEN_STATES =
            Set.of(
                    1404 // 城市声望尚未完整实现，开启后会错误下发采矿任务。
                    );
    // 所有账号的安全默认开放状态；玩家持久化值仍可覆盖这些默认值。
    public static final Set<Integer> DEFAULT_OPEN_STATES =
            GameData.getOpenStateList().stream()
                    .filter(s -> Native48OpenStates.contains(s.getId()))
                    .filter(
                            s ->
                                    s.isDefaultState() && !s.isAllowClientOpen()
                                            || ((s.getCond().size() == 1)
                                                    && (s.getCond().get(0).getCondType()
                                                            == OpenStateCondType.OPEN_STATE_COND_PLAYER_LEVEL)
                                                    && (s.getCond().get(0).getParam() == 1))
                                            // 派蒙入口必须开启，否则聊天功能不可用。
                                            || s.getId() == 1)
                    .map(OpenStateData::getId)
                    .filter(s -> !BLACKLIST_OPEN_STATES.contains(s))
                    .filter(s -> !IGNORED_OPEN_STATES.contains(s))
                    .collect(Collectors.toSet());

    public PlayerProgressManager(Player player) {
        super(player);
    }

    /** 处理玩家登录时的进度恢复。 */
    public void onPlayerLogin() {
        this.initializeNative48Ui();

        // 补开已经满足条件、但旧存档尚未记录的开放状态。
        this.tryUnlockOpenStates(false);

        // 按需补充神像任务。
        this.addStatueQuestsOnLogin();

        if (!GAME_OPTIONS.questing.enabled) {
            // 未启用任务系统时开放首个神像与地图区域。
            this.player.getUnlockedScenePoints(3).add(7);
            this.player.getUnlockedSceneAreas(3).add(1);
            // 未启用任务系统时允许玩家进入全部区域。
            this.setOpenState(47, 1, true);
        }
    }

    /**
     * 将旧的“全部开放”存档迁移为原生 4.8 的条件开放状态。
     *
     * <p>只处理原生 4.8 状态表，不修改场景区域、传送点和任务进度。私服跳过了官方早期流程，因此商城与祈愿入口单独保留开启；
     * 一次性引导、全局限制以及未满足条件的活动状态保持关闭。
     */
    private void initializeNative48Ui() {
        var states = this.player.getOpenStates();
        long nativeEntryCount = states.keySet().stream().filter(Native48OpenStates::contains).count();
        long enabledNativeCount =
                states.entrySet().stream()
                        .filter(entry -> Native48OpenStates.contains(entry.getKey()))
                        .filter(entry -> entry.getValue() != 0)
                        .count();
        boolean legacyAllOn =
                this.player.isNative48UiInitialized()
                        && nativeEntryCount == Native48OpenStates.COUNT
                        && enabledNativeCount >= Native48OpenStates.COUNT - 5
                        && states.getOrDefault(Native48OpenStates.GUIDE_GACHA, 1) == 0
                        && states.getOrDefault(48, 1) == 0;

        // 清除混入存档的非 4.8 编号；旧的全开存档必须先归零，再按真实条件补开。
        states.keySet().removeIf(id -> !Native48OpenStates.contains(id));
        if (legacyAllOn) {
            states.clear();
        }

        DEFAULT_OPEN_STATES.forEach(id -> states.putIfAbsent(id, 1));

        // 私服跳过了任务 2010001，但两个入口仍必须彼此独立，不能开启一次性祈愿引导。
        states.put(Native48OpenStates.GACHA, 1);
        states.put(Native48OpenStates.SHOP_MALL, 1);
        states.put(Native48OpenStates.GUIDE_GACHA, 0);
        states.put(48, 0);

        this.player.setNative48UiInitialized(true);
        this.player.save();
        Grasscutter.getLogger()
                .info(
                        "[4.8] 原生开放状态已规范化：uid={}, legacyAllOn={}, entries={}, enabled={}, gacha={}, shop={}, guideGacha={}",
                        this.player.getUid(),
                        legacyAllOn,
                        states.size(),
                        states.values().stream().filter(value -> value != 0).count(),
                        states.getOrDefault(Native48OpenStates.GACHA, 0),
                        states.getOrDefault(Native48OpenStates.SHOP_MALL, 0),
                        states.getOrDefault(Native48OpenStates.GUIDE_GACHA, 0));
    }

    /**********
     * Direct getters and setters for open states.
     **********/
    public int getOpenState(int openState) {
        return this.player.getOpenStates().getOrDefault(openState, 0);
    }

    private void setOpenState(int openState, int value, boolean sendNotify) {
        int previousValue = this.player.getOpenStates().getOrDefault(openState, -1 /* non-existent */);

        if (value != previousValue) {
            this.player.getOpenStates().put(openState, value);

            this.player
                    .getQuestManager()
                    .queueEvent(QuestCond.QUEST_COND_OPEN_STATE_EQUAL, openState, value);

            if (sendNotify) {
                player.getSession().send(new PacketOpenStateChangeNotify(openState, value));
            }
        }
    }

    private void setOpenState(int openState, int value) {
        this.setOpenState(openState, value, true);
    }

    /**********
     * Condition checking for setting open states.
     **********/
    private boolean areConditionsMet(OpenStateData openState) {
        // 任意一个条件不满足时都不能开启该状态。
        for (var condition : openState.getCond()) {
            switch (condition.getCondType()) {
                case OPEN_STATE_COND_PLAYER_LEVEL -> {
                    if (this.player.getLevel() < condition.getParam()) {
                        return false;
                    }
                }
                case OPEN_STATE_COND_QUEST -> {
                    // 子任务必须已经完成。
                    var quest = this.player.getQuestManager().getQuestById(condition.getParam());
                    if (quest == null || quest.getState() != QuestState.QUEST_STATE_FINISHED) {
                        return false;
                    }
                }
                case OPEN_STATE_COND_PARENT_QUEST -> {
                    // 主任务必须已经完成。
                    var mainQuest = this.player.getQuestManager().getMainQuestById(condition.getParam());
                    if (mainQuest == null
                            || mainQuest.getState() != ParentQuestState.PARENT_QUEST_STATE_FINISHED) {
                        return false;
                    }
                }
                case OPEN_STATE_OFFERING_LEVEL, OPEN_STATE_CITY_REPUTATION_LEVEL -> {
                    // 供奉等级与城市声望尚未接入，不能把未知条件当作满足。
                    return false;
                }
            }
        }

        // 没有发现不满足的条件。
        return true;
    }

    /**********
     * 处理客户端通过 SetOpenStateReq 提交的开放状态。
     **********/
    public void setOpenStateFromClient(int openState, int value) {
        Grasscutter.getLogger()
                .info(
                        "[4.8] 客户端提交开放状态：uid={}, state={}, value={}",
                        this.player.getUid(),
                        openState,
                        value);

        // 一次性祈愿引导由客户端流程自行管理，服务端不能把它持久化为开启状态。
        if (openState == Native48OpenStates.GUIDE_GACHA) {
            this.player.getOpenStates().put(Native48OpenStates.GUIDE_GACHA, 0);
            this.player.sendPacket(
                    new PacketSetOpenStateRsp(Native48OpenStates.GUIDE_GACHA, 0));
            return;
        }

        // 先确认该开放状态在服务端资源中存在。
        OpenStateData data = GameData.getOpenStateDataMap().get(openState);
        if (data == null) {
            this.player.sendPacket(new PacketSetOpenStateRsp(Retcode.RET_FAIL));
            return;
        }

        // 只接受资源明确允许客户端修改且当前条件已经满足的状态。
        if (!data.isAllowClientOpen() || !this.areConditionsMet(data)) {
            this.player.sendPacket(new PacketSetOpenStateRsp(Retcode.RET_FAIL));
            return;
        }

        // 校验通过后再持久化并回传确认。
        this.setOpenState(openState, value);
        this.player.sendPacket(new PacketSetOpenStateRsp(openState, value));
    }

    /** 忽略条件和权限，强制设置开放状态。 */
    public void forceSetOpenState(int openState, int value) {
        this.setOpenState(openState, value);
    }

    /** 补开已经满足全部条件的开放状态。 */
    public void tryUnlockOpenStates(boolean sendNotify) {
        // 只检查尚未开放的原生 4.8 状态。
        var lockedStates =
                GameData.getOpenStateList().stream()
                        .filter(s -> Native48OpenStates.contains(s.getId()))
                        .filter(s -> this.player.getOpenStates().getOrDefault(s.getId(), 0) == 0)
                        .toList();

        // 客户端自行开启的状态、黑名单和忽略列表均不能由服务端自动开启。
        for (var state : lockedStates) {
            if (!state.isAllowClientOpen()
                    && this.areConditionsMet(state)
                    && !BLACKLIST_OPEN_STATES.contains(state.getId())
                    && !IGNORED_OPEN_STATES.contains(state.getId())) {
                this.setOpenState(state.getId(), 1, sendNotify);
            }
        }
    }

    public void tryUnlockOpenStates() {
        this.tryUnlockOpenStates(true);
    }

    /******************************************************************************************************************
     ******************************************************************************************************************
     * MAP AREAS AND POINTS
     ******************************************************************************************************************
     *****************************************************************************************************************/
    private void addStatueQuestsOnLogin() {
        // Get all currently existing subquests for the "unlock all statues" main quest.
        var statueMainQuest = GameData.getMainQuestDataMap().get(303);
        var statueSubQuests = statueMainQuest.getSubQuests();

        // Add the main statue quest if it isn't active yet.
        var statueGameMainQuest = this.player.getQuestManager().getMainQuestById(303);
        if (statueGameMainQuest == null) {
            this.player.getQuestManager().addQuest(30302);
            statueGameMainQuest = this.player.getQuestManager().getMainQuestById(303);
        }

        // Set all subquests to active if they aren't already finished.
        for (var subData : statueSubQuests) {
            var subGameQuest = statueGameMainQuest.getChildQuestById(subData.getSubId());
            if (subGameQuest != null && subGameQuest.getState() == QuestState.QUEST_STATE_UNSTARTED) {
                this.player.getQuestManager().addQuest(subData.getSubId());
            }
        }
    }

    public boolean unlockTransPoint(int sceneId, int pointId, boolean isStatue) {
        // Check whether the unlocked point exists and whether it is still locked.
        ScenePointEntry scenePointEntry = GameData.getScenePointEntryById(sceneId, pointId);

        if (scenePointEntry == null || this.player.getUnlockedScenePoints(sceneId).contains(pointId)) {
            return false;
        }

        // Add the point to the list of unlocked points for its scene.
        this.player.getUnlockedScenePoints(sceneId).add(pointId);
        // Persist before notifying the client so a reconnect cannot restore the locked state.
        this.player.save();

        // Give primogems  and Adventure EXP for unlocking.
        this.player.getInventory().addItem(201, 5, ActionReason.UnlockPointReward);
        this.player.getInventory().addItem(102, isStatue ? 50 : 10, ActionReason.UnlockPointReward);

        // this.player.sendPacket(new
        // PacketPlayerPropChangeReasonNotify(this.player.getProperty(PlayerProperty.PROP_PLAYER_EXP),
        // PlayerProperty.PROP_PLAYER_EXP, PropChangeReason.PROP_CHANGE_REASON_PLAYER_ADD_EXP));

        // Fire quest trigger for trans point unlock.
        this.player
                .getQuestManager()
                .queueEvent(QuestContent.QUEST_CONTENT_UNLOCK_TRANS_POINT, sceneId, pointId);
        this.player
                .getScene()
                .getScriptManager()
                .callEvent(new ScriptArgs(0, EVENT_UNLOCK_TRANS_POINT, sceneId, pointId));

        // Send packet.
        this.player.sendPacket(new PacketScenePointUnlockNotify(sceneId, pointId));
        return true;
    }

    public void unlockSceneArea(int sceneId, int areaId) {
        // Add the area to the list of unlocked areas in its scene.
        this.player.getUnlockedSceneAreas(sceneId).add(areaId);

        // Native 4.8 refreshes the area's full persisted state through GetSceneAreaRsp.
        this.player.sendPacket(new PacketGetSceneAreaRsp(this.player, sceneId));
    }

    /** Give replace costume to player (Amber, Jean, Mona, Rosaria) */
    public void addReplaceCostumes() {
        var currentPlayerCostumes = player.getCostumeList();
        GameData.getAvatarReplaceCostumeDataMap()
                .keySet()
                .forEach(
                        costumeId -> {
                            if (GameData.getAvatarCostumeDataMap().get(costumeId) == null
                                    || currentPlayerCostumes.contains(costumeId)) {
                                return;
                            }
                            this.player.addCostume(costumeId);
                        });
    }

    /** Quest progress */
    public void addQuestProgress(int id, int count) {
        var newCount = player.getPlayerProgress().addToCurrentProgress(String.valueOf(id), count);
        player.save();
        player
                .getQuestManager()
                .queueEvent(QuestContent.QUEST_CONTENT_ADD_QUEST_PROGRESS, id, newCount);
    }

    /** Item history */
    public void addItemObtainedHistory(int id, int count) {
        var newCount = player.getPlayerProgress().addToItemHistory(id, count);
        player.save();
        player.getQuestManager().queueEvent(QuestCond.QUEST_COND_HISTORY_GOT_ANY_ITEM, id, newCount);
    }

    /******************************************************************************************************************
     ******************************************************************************************************************
     * SCENETAGS
     ******************************************************************************************************************
     *****************************************************************************************************************/
    public void addSceneTag(int sceneId, int sceneTagId) {
		player.getSceneTags().computeIfAbsent(sceneId, k -> new HashSet<>()).add(sceneTagId);

		player.sendPacket(new PacketPlayerWorldSceneInfoListNotify(player));
		player.save();
	}

	public void delSceneTag(int sceneId, int sceneTagId) {
		if (player.getSceneTags().get(sceneId) == null) {
			return;
		}

		player.getSceneTags().get(sceneId).remove(sceneTagId);

		if (player.getSceneTags().get(sceneId).isEmpty()) {
			player.getSceneTags().remove(sceneId);
		}

		player.sendPacket(new PacketPlayerWorldSceneInfoListNotify(player));
		player.save();
	}

    public boolean checkSceneTag(int sceneId, int sceneTagId) {
        return player.getSceneTags().get(sceneId).contains(sceneTagId);
    }
}
