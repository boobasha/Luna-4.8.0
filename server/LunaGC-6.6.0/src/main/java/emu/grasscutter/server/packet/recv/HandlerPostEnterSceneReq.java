package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.quest.enums.QuestContent;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.PostEnterSceneReqOuterClass.PostEnterSceneReq;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketPlayerWorldSceneInfoListNotify;
import emu.grasscutter.server.packet.send.PacketPostEnterSceneRsp;
import emu.grasscutter.server.packet.send.PacketSceneEntityAppearNotify;
import emu.grasscutter.server.packet.send.PacketSceneTeamUpdateNotify;

@Opcodes(PacketOpcodes.PostEnterSceneReq)
public class HandlerPostEnterSceneReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        PostEnterSceneReq req = PostEnterSceneReq.parseFrom(payload);

        var player = session.getPlayer();
        var scene = player.getScene();
        var questManager = player.getQuestManager();

        switch (scene.getSceneType()) {
            case SCENE_ROOM ->
                    questManager.queueEvent(
                            QuestContent.QUEST_CONTENT_ENTER_ROOM,
                            scene.getId(),
                            0);

            case SCENE_WORLD -> {
                questManager.queueEvent(QuestContent.QUEST_CONTENT_ENTER_MY_WORLD, scene.getId());
                questManager.queueEvent(QuestContent.QUEST_CONTENT_ENTER_MY_WORLD_SCENE, scene.getId());
            }

            case SCENE_DUNGEON -> {
                var dungeonManager = scene.getDungeonManager();
                if (dungeonManager != null) {
                    dungeonManager.startDungeon();
                }
            }
        }

        questManager.queueEvent(QuestContent.QUEST_CONTENT_LEAVE_SCENE, scene.getPrevScene());

        session.send(new PacketPostEnterSceneRsp(player));

        // 4.8 在收到 PostEnterSceneRsp 后才稳定接收本地角色实体。
        // 此处只重发队伍与当前角色实体；完整角色列表已在登录时发送，重复发送会让客户端反复重建角色缓存。
        session.send(new PacketSceneTeamUpdateNotify(player));
        var currentAvatar = player.getTeamManager().getCurrentAvatarEntity();
        if (currentAvatar != null) {
            session.send(new PacketSceneEntityAppearNotify(currentAvatar));
        }

        // 场景标签会影响地形和机关状态，进入场景后重新应用已保存的标签。
        if (player.getSceneTags() != null && !player.getSceneTags().isEmpty()) {
            session.send(new PacketPlayerWorldSceneInfoListNotify(player));
        }
    }
}
