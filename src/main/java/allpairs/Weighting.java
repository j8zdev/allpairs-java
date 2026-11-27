package allpairs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

final class Weighting {
    private final int n;
    private final PairsStorage pairs;
    private final Set<List<String>> impossible;
    private final boolean spreadSpentValues;
    private final List<List<Item>> workingItemMatrix = new ArrayList<>();

    Weighting(
            int n,
            PairsStorage pairs,
            Set<List<String>> impossible,
            List<List<Item>> itemMatrix,
            boolean spreadSpentValues) {
        this.n = n;
        this.pairs = pairs;
        this.impossible = impossible;
        this.spreadSpentValues = spreadSpentValues;
        for (List<Item> items : itemMatrix) {
            workingItemMatrix.add(new ArrayList<>(items));
        }
    }

    List<Item> sort(Item[] current, int num) {
        List<Set<List<String>>> combs = pairs.getCombs();
        List<Item> candidateRow = new ArrayList<>();
        int slot = -1;
        for (int i = 0; i < current.length; i++) {
            if (i == num) {
                slot = candidateRow.size();
                candidateRow.add(null);
            } else if (current[i] != null) {
                candidateRow.add(current[i]);
            }
        }

        List<Item> items = workingItemMatrix.get(num);
        for (Item item : items) {
            Node dataNode = pairs.getNodeInfo(item);
            candidateRow.set(slot, item);

            int[] newCombs = new int[n];
            for (int k = 0; k < n; k++) {
                Set<List<String>> known = combs.get(k);
                boolean skipImpossible = k == n - 1 && !impossible.isEmpty();
                int[] count = new int[1];
                PairsStorage.forEachCombination(
                        candidateRow,
                        k + 1,
                        key -> {
                            if (!known.contains(key)
                                    && !(skipImpossible && impossible.contains(key))) {
                                count[0]++;
                            }
                        });
                newCombs[k] = count[0];
            }

            int[] weights = new int[n + (spreadSpentValues ? 4 : 3)];
            int w = 0;
            weights[w++] = -newCombs[n - 1];
            if (spreadSpentValues) {
                weights[w++] = item.remaining > 0 ? -1 : item.uses;
            }
            weights[w++] = dataNode.out.size();
            for (int k = n - 2; k >= 0; k--) {
                weights[w++] = newCombs[k];
            }
            weights[w++] = -dataNode.counter;
            weights[w] = -dataNode.in.size();

            item.weights = weights;
        }

        // stabile Sortierung wie in Python: Voraussetzung für die Parität mit allpairspy
        items.sort((lhs, rhs) -> Arrays.compare(lhs.weights, rhs.weights));
        return items;
    }
}
