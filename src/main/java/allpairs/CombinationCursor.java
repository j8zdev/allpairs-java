package allpairs;

import java.util.List;

final class CombinationCursor {
    private final List<List<Item>> itemMatrix;
    private final int n;
    private final int width;
    private int[] params;
    private int[] values;
    private boolean started;

    CombinationCursor(List<List<Item>> itemMatrix, int n) {
        this.itemMatrix = itemMatrix;
        this.n = n;
        this.width = itemMatrix.size();
        if (n <= width) {
            params = new int[n];
            for (int i = 0; i < n; i++) {
                params[i] = i;
            }
            values = new int[n];
        }
    }

    Item[] next() {
        if (params == null || (started && !advance())) {
            return null;
        }
        started = true;
        Item[] combination = new Item[width];
        for (int j = 0; j < n; j++) {
            combination[params[j]] = itemMatrix.get(params[j]).get(values[j]);
        }
        return combination;
    }

    private boolean advance() {
        for (int j = n - 1; j >= 0; j--) {
            values[j]++;
            if (values[j] < itemMatrix.get(params[j]).size()) {
                return true;
            }
            values[j] = 0;
        }
        int i = n - 1;
        while (i >= 0 && params[i] == i + width - n) {
            i--;
        }
        if (i < 0) {
            params = null;
            return false;
        }
        params[i]++;
        for (int j = i + 1; j < n; j++) {
            params[j] = params[j - 1] + 1;
        }
        return true;
    }
}
