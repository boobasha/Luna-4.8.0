package emu.grasscutter.scripts.data;

import java.util.*;
import lombok.*;

@ToString
@Setter
public class SceneSuite {
    // make it refer the default empty list to avoid NPE caused by some group
    // Lua data from different resource dumps does not always preserve the same
    // Java scalar type (for example Integer vs Double/String). Normalize keys in
    // init instead of relying on an unchecked generic cast from the serializer.
    public List<?> monsters = List.of();
    public List<?> gadgets = List.of();
    public List<?> triggers = List.of();
    public List<?> regions = List.of();
    public int rand_weight;

    public boolean ban_refresh = false;

    public transient List<SceneMonster> sceneMonsters = List.of();
    public transient List<SceneGadget> sceneGadgets = List.of();
    public transient List<SceneTrigger> sceneTriggers = List.of();
    public transient List<SceneRegion> sceneRegions = List.of();

    private static List<?> safeList(List<?> values) {
        return values == null ? List.of() : values;
    }

    private static Integer toIntegerKey(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.valueOf(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static String toStringKey(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    public void init(SceneGroup sceneGroup) {
        if (sceneGroup.monsters != null) {
            this.sceneMonsters =
                    new ArrayList<>(
                            safeList(this.monsters).stream()
                                    .map(SceneSuite::toIntegerKey)
                                    .filter(Objects::nonNull)
                                    .map(sceneGroup.monsters::get)
                                    .filter(Objects::nonNull)
                                    .toList());
        }

        if (sceneGroup.gadgets != null) {
            this.sceneGadgets =
                    new ArrayList<>(
                            safeList(this.gadgets).stream()
                                    .map(SceneSuite::toIntegerKey)
                                    .filter(Objects::nonNull)
                                    .map(sceneGroup.gadgets::get)
                                    .filter(Objects::nonNull)
                                    .toList());
        }

        if (sceneGroup.triggers != null) {
            this.sceneTriggers =
                    new ArrayList<>(
                            safeList(this.triggers).stream()
                                    .map(SceneSuite::toStringKey)
                                    .filter(Objects::nonNull)
                                    .map(sceneGroup.triggers::get)
                                    .filter(Objects::nonNull)
                                    .toList());
        }
        if (sceneGroup.regions != null) {
            this.sceneRegions =
                    new ArrayList<>(
                            safeList(this.regions).stream()
                                    .map(SceneSuite::toIntegerKey)
                                    .filter(Objects::nonNull)
                                    .map(sceneGroup.regions::get)
                                    .filter(Objects::nonNull)
                                    .toList());
        }
    }
}
