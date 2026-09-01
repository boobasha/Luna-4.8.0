package emu.grasscutter.game.gacha;

import java.util.List;

/** 与协议版本无关的卡池展示数据，网络层据此编码原生 4.8 响应。 */
public record GachaBannerView(
        int gachaType,
        int scheduleId,
        int beginTime,
        int endTime,
        int costItemId,
        int costItemNum,
        int tenCostItemNum,
        String prefabPath,
        String previewPrefabPath,
        int gachaTimesLimit,
        String recordUrl,
        String probabilityUrl,
        int leftGachaTimes,
        String titleTextmap,
        List<Integer> displayUp5Items,
        List<Integer> displayUp4Items,
        List<UpInfo> upInfos,
        boolean newWish) {

    public GachaBannerView {
        displayUp5Items = List.copyOf(displayUp5Items);
        displayUp4Items = List.copyOf(displayUp4Items);
        upInfos = List.copyOf(upInfos);
    }

    /** 卡池概率提升分组；1 为五星展示，2 为四星展示。 */
    public record UpInfo(List<Integer> itemIds, int itemParentType) {
        public UpInfo {
            itemIds = List.copyOf(itemIds);
        }
    }
}
