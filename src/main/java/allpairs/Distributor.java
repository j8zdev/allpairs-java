package allpairs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

final class Distributor {
    private static final int MAX_PASSES = 8;

    private final int n;
    private final List<String> parameterNames;
    private final List<List<Item>> itemMatrix;
    private final ConstraintNetwork network;
    private final List<Distribution<Object>> distributions = new ArrayList<>();

    Distributor(
            AllPairsBuilder builder,
            List<String> parameterNames,
            List<List<Item>> itemMatrix,
            ConstraintNetwork network) {
        this.n = builder.n;
        this.parameterNames = parameterNames;
        this.itemMatrix = itemMatrix;
        this.network = network;

        for (int i = 0; i < parameterNames.size(); i++) {
            distributions.add(Distributions.BALANCED);
        }
        for (Map.Entry<String, Distribution<?>> entry : builder.distributions.entrySet()) {
            String name = entry.getKey();
            int index = parameterNames.indexOf(name);
            if (index < 0) {
                throw new IllegalArgumentException(
                        "distribution refers to unknown parameter '" + name + "'");
            }
            if (entry.getValue() instanceof Distributions.Preferred<?> preferred
                    && !builder.parameters.get(name).contains(preferred.value())) {
                throw new IllegalArgumentException(
                        "preferred value '" + preferred.value()
                                + "' is not a value of parameter '" + name + "'");
            }
            distributions.set(index, untyped(entry.getValue()));
        }
    }

    @SuppressWarnings("unchecked")
    private static Distribution<Object> untyped(Distribution<?> distribution) {
        return (Distribution<Object>) distribution;
    }

    void distribute(List<OpenRow> openRows, List<List<Item>> allRows) {
        int width = itemMatrix.size();
        boolean any = false;
        for (Distribution<Object> distribution : distributions) {
            any |= distribution != Distributions.NONE;
        }
        if (!any || openRows.isEmpty()) {
            return;
        }

        Map<List<String>, Integer> coverage = new HashMap<>();
        Set<List<String>> rowIds = new HashSet<>();
        int[][] uses = new int[width][];
        for (int i = 0; i < width; i++) {
            uses[i] = new int[itemMatrix.get(i).size()];
        }
        for (List<Item> row : allRows) {
            PairsStorage.forEachCombination(row, n, key -> coverage.merge(key, 1, Integer::sum));
            rowIds.add(Item.ids(row));
            for (Item item : row) {
                uses[item.parameter][item.index]++;
            }
        }

        boolean moved = true;
        for (int pass = 0; moved && pass < MAX_PASSES; pass++) {
            moved = false;
            for (OpenRow open : openRows) {
                for (int i = 0; i < width; i++) {
                    if (open.chosen()[i] && distributions.get(i) != Distributions.NONE) {
                        moved |= redistribute(open.items(), i, coverage, rowIds, uses[i]);
                    }
                }
            }
        }
    }

    private boolean redistribute(
            List<Item> row,
            int i,
            Map<List<String>, Integer> coverage,
            Set<List<String>> rowIds,
            int[] uses) {
        Item old = row.get(i);
        boolean[] needed = new boolean[1];
        forEachCombinationWith(row, i, key -> needed[0] |= coverage.get(key) < 2);
        if (needed[0]) {
            return false;
        }

        Map<Object, Integer> frequencies = new LinkedHashMap<>();
        Map<Object, Item> byValue = new HashMap<>();
        Item[] candidate = row.toArray(new Item[0]);
        for (Item item : itemMatrix.get(i)) {
            if (item != old) {
                candidate[i] = item;
                if (rowIds.contains(Item.ids(Arrays.asList(candidate)))
                        || !network.satisfiesConstraintsOf(i, candidate)) {
                    continue;
                }
            }
            if (byValue.putIfAbsent(item.value, item) == null) {
                frequencies.put(item.value, uses[item.index] - (item == old ? 1 : 0));
            }
        }
        if (frequencies.size() < 2) {
            return false;
        }

        Object value = distributions.get(i).choose(Collections.unmodifiableMap(frequencies));
        Item chosen = byValue.get(value);
        if (chosen == null) {
            throw new IllegalStateException(
                    "distribution of parameter '" + parameterNames.get(i) + "' chose '" + value
                            + "', which is not one of the offered values " + frequencies.keySet());
        }
        if (chosen == old) {
            return false;
        }

        forEachCombinationWith(row, i, key -> coverage.merge(key, -1, Integer::sum));
        rowIds.remove(Item.ids(row));
        row.set(i, chosen);
        forEachCombinationWith(row, i, key -> coverage.merge(key, 1, Integer::sum));
        rowIds.add(Item.ids(row));
        uses[old.index]--;
        uses[chosen.index]++;
        return true;
    }

    private void forEachCombinationWith(
            List<Item> row, int position, Consumer<List<String>> action) {
        int others = row.size() - 1;
        int k = n - 1;
        if (k > others) {
            return;
        }
        int[] idx = new int[k];
        for (int j = 0; j < k; j++) {
            idx[j] = j;
        }
        while (true) {
            String[] ids = new String[n];
            int w = 0;
            boolean placed = false;
            for (int j = 0; j < k; j++) {
                int p = idx[j] < position ? idx[j] : idx[j] + 1;
                if (!placed && p > position) {
                    ids[w++] = row.get(position).id;
                    placed = true;
                }
                ids[w++] = row.get(p).id;
            }
            if (!placed) {
                ids[w] = row.get(position).id;
            }
            action.accept(List.of(ids));

            int j = k - 1;
            while (j >= 0 && idx[j] == j + others - k) {
                j--;
            }
            if (j < 0) {
                return;
            }
            idx[j]++;
            for (int m = j + 1; m < k; m++) {
                idx[m] = idx[m - 1] + 1;
            }
        }
    }
}
