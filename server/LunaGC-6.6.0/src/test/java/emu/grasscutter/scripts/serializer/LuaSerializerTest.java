package emu.grasscutter.scripts.serializer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;

final class LuaSerializerTest {
    private final LuaSerializer serializer = new LuaSerializer();

    @Test
    void serializesUnboundedWildcardList() {
        var result = serializer.toObject(UnboundedListHolder.class, tableWithValues(11, 22));

        assertNotNull(result.values);
        assertEquals(List.of(11, 22), result.values);
    }

    @Test
    void serializesUpperBoundedWildcardList() {
        var result = serializer.toObject(UpperBoundedListHolder.class, tableWithValues(33, 44));

        assertNotNull(result.values);
        assertEquals(List.of(33, 44), result.values);
    }

    private static LuaTable tableWithValues(int first, int second) {
        var values = new LuaTable();
        values.set(1, LuaValue.valueOf(first));
        values.set(2, LuaValue.valueOf(second));

        var table = new LuaTable();
        table.set("values", values);
        return table;
    }

    public static final class UnboundedListHolder {
        private List<?> values;

        public void setValues(List<?> values) {
            this.values = values;
        }
    }

    public static final class UpperBoundedListHolder {
        private List<? extends Number> values;

        public void setValues(List<? extends Number> values) {
            this.values = values;
        }
    }
}
