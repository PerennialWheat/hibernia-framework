package io.paradaux.hibernia.framework.menu;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class ChestLayoutTest {
    @Test
    void everyRowIsOrderedSymmetricAndInsideTheChest() {
        for (int count = 1; count <= 9; count++) {
            int previous = -1;
            for (int i = 0; i < count; i++) {
                int column = ChestLayout.column(i, count);
                assertTrue(column > previous && column < 9);
                assertEquals(8 - column, ChestLayout.column(count - 1 - i, count));
                previous = column;
            }
        }
        assertThrows(IllegalArgumentException.class, () -> ChestLayout.column(0, 10));
    }
}
