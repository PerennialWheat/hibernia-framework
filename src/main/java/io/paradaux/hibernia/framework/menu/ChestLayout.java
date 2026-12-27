package io.paradaux.hibernia.framework.menu;

/** Position a row in a nine-column inventory, leaving the middle open for even counts. */
public final class ChestLayout {
    private ChestLayout() {}

    public static int column(int index, int count) {
        if (count < 1 || count > 9 || index < 0 || index >= count)
            throw new IllegalArgumentException("Invalid chest row");
        int offset = index - count / 2;
        return 4 + offset + (count % 2 == 0 && offset >= 0 ? 1 : 0);
    }
}
