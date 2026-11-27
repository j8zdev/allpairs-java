package allpairs;

import java.util.ArrayList;
import java.util.List;

final class Item {
    final String id;
    final Object value;
    int parameter;
    int index;
    int[] weights = new int[0];
    int uses;
    long remaining;

    Item(String id, Object value) {
        this.id = id;
        this.value = value;
    }

    static List<String> ids(List<Item> items) {
        List<String> ids = new ArrayList<>(items.size());
        for (Item item : items) {
            ids.add(item.id);
        }
        return ids;
    }

    @Override
    public String toString() {
        return "Item{id=" + id + ", value=" + value + "}";
    }
}
