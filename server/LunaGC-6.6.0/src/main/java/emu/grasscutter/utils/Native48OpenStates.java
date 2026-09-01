package emu.grasscutter.utils;

/** 原生 4.8 OpenState 编号边界。 */
public final class Native48OpenStates {
    public static final int COUNT = 370;
    public static final int GACHA = 31;
    public static final int GUIDE_GACHA = 32;
    public static final int SHOP_MALL = 900;

    /** 从原生 4.8 OpenStateConfigData.json 提取的精确编号范围。 */
    private static final int[][] RANGES = {
        {1, 41}, {43, 45}, {47, 92},
        {800, 803}, {900, 903},
        {1001, 1013}, {1100, 1104}, {1200, 1202}, {1300, 1301},
        {1401, 1412}, {1500, 1505}, {1600, 1600}, {1700, 1700},
        {2000, 2005}, {2100, 2106}, {2200, 2201}, {2205, 2206}, {2210, 2212},
        {2400, 2403}, {2500, 2501}, {2600, 2601}, {2700, 2704}, {2800, 2801},
        {3000, 3007}, {3100, 3103}, {3200, 3201},
        {3300, 3309}, {3311, 3314}, {3400, 3400}, {3500, 3506},
        {3600, 3601}, {3611, 3616}, {3700, 3705}, {3710, 3723},
        {3750, 3751}, {3760, 3761}, {3800, 3805},
        {4000, 4010}, {4100, 4112}, {4200, 4204}, {4206, 4208},
        {4210, 4220}, {4300, 4304}, {4400, 4404},
        {4501, 4517}, {4519, 4523}, {4525, 4526},
        {4601, 4616}, {4700, 4710}, {4801, 4810}, {4812, 4813}, {4820, 4823}
    };

    private Native48OpenStates() {}

    public static boolean contains(int id) {
        for (var range : RANGES) {
            if (id >= range[0] && id <= range[1]) {
                return true;
            }
        }
        return false;
    }
}
