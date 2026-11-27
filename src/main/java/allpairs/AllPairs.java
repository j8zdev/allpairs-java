package allpairs;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SequencedMap;
import java.util.Set;

/** Pairwise-/n-wise-Testfallgenerator, siehe docs/dokumentation.md. */
public final class AllPairs {
    private final int n;
    private final Parameters parameters;
    private final List<List<Item>> itemMatrix = new ArrayList<>();
    private final Map<String, Item> itemsById = new HashMap<>();
    private final PairsStorage pairs;
    private final long maxUniquePairsExpected;
    private final ConstraintNetwork network;
    private final Weighting weighting;
    private final Distributor distributor;
    private final boolean spreadSpentValues;
    private final Set<List<String>> impossible = new HashSet<>();
    private final Deque<PendingRow> pendingRows = new ArrayDeque<>();
    private final Set<List<String>> previousRowIds = new HashSet<>();
    private CombinationCursor completion;

    private final List<List<Item>> registeredRows = new ArrayList<>();

    private final List<Map<String, Object>> unchanged = new ArrayList<>();
    private int droppedCount;

    public static AllPairsBuilder builder(SequencedMap<String, ? extends List<?>> parameters) {
        return new AllPairsBuilder(parameters);
    }

    AllPairs(AllPairsBuilder builder) {
        this.n = builder.n;
        checkParameters(builder.parameters, n);
        this.parameters =
                new Parameters(builder.parameters.keySet(), builder.computed, builder.passThrough);
        this.pairs = new PairsStorage(n);

        long[] sizes = createItems(builder.parameters);
        this.maxUniquePairsExpected = sumOfProducts(sizes, -1, n);
        for (int i = 0; i < sizes.length; i++) {
            long combinations = sumOfProducts(sizes, i, n - 1);
            for (Item item : itemMatrix.get(i)) {
                item.remaining = combinations;
            }
        }

        this.network = new ConstraintNetwork(builder.constraints, parameters, itemMatrix);
        this.spreadSpentValues = !network.isEmpty();
        this.weighting = new Weighting(n, pairs, impossible, itemMatrix, spreadSpentValues);
        this.distributor = new Distributor(builder, parameters.names(), itemMatrix, network);

        network.propagateInitially();
        findImpossibleCombinations();

        if (builder.previouslyTested != null) {
            for (Map<String, ?> row : builder.previouslyTested) {
                addPreviouslyTested(row);
            }
        }
    }

    private static void checkParameters(Map<String, ? extends List<?>> parameters, int n) {
        if (n < 1) {
            throw new IllegalArgumentException("n must be at least 1");
        }
        for (List<?> values : parameters.values()) {
            if (values == null || values.isEmpty()) {
                throw new IllegalArgumentException(
                        "each parameter arrays must have at least one item");
            }
        }
    }

    private long[] createItems(SequencedMap<String, ? extends List<?>> parameters) {
        long[] sizes = new long[parameters.size()];
        int paramIdx = 0;
        for (List<?> values : parameters.values()) {
            List<Item> items = new ArrayList<>();
            for (int valueIdx = 0; valueIdx < values.size(); valueIdx++) {
                Item item = new Item("a" + paramIdx + "v" + valueIdx, values.get(valueIdx));
                item.parameter = paramIdx;
                item.index = valueIdx;
                items.add(item);
                itemsById.put(item.id, item);
            }
            itemMatrix.add(List.copyOf(items));
            sizes[paramIdx++] = values.size();
        }
        return sizes;
    }

    Result run() {
        int width = itemMatrix.size();
        List<OpenRow> openRows = new ArrayList<>();

        List<PendingRow> completedRows = new ArrayList<>();
        List<List<Item>> completedItems = new ArrayList<>();
        while (!pendingRows.isEmpty()) {
            PendingRow pending = pendingRows.poll();
            List<Item> completed = search(pending.pinned());
            if (completed == null || !previousRowIds.add(Item.ids(completed))) {
                droppedCount++;
            } else {
                register(completed);
                completedRows.add(pending);
                completedItems.add(completed);
                boolean[] chosen = new boolean[width];
                for (int i = 0; i < width; i++) {
                    chosen[i] = pending.pinned()[i] == null;
                }
                openRows.add(new OpenRow(completed, chosen));
            }
        }

        List<List<Item>> generatedItems = new ArrayList<>();
        List<Item> row;
        while ((row = nextGenerated()) != null) {
            generatedItems.add(row);
            boolean[] chosen = new boolean[width];
            Arrays.fill(chosen, true);
            openRows.add(new OpenRow(row, chosen));
        }

        distributor.distribute(openRows, registeredRows);

        List<Map<String, Object>> rows = new ArrayList<>(unchanged);
        for (int i = 0; i < completedRows.size(); i++) {
            rows.add(parameters.toRow(completedItems.get(i), completedRows.get(i).previous()));
        }
        for (List<Item> items : generatedItems) {
            rows.add(parameters.toRow(items, null));
        }
        return new Result(
                Collections.unmodifiableList(rows),
                unchanged.size(),
                completedRows.size(),
                generatedItems.size(),
                droppedCount);
    }

    private List<Item> nextGenerated() {
        if (completion == null) {
            if (isEverythingCovered()) {
                return null;
            }
            List<Item> chosen = search(new Item[itemMatrix.size()]);
            if (chosen == null) {
                return null;
            }
            if (countNewCombinations(chosen) > 0) {
                register(chosen);
                return chosen;
            }
            completion = new CombinationCursor(itemMatrix, n);
        }

        Item[] combination;
        while (!isEverythingCovered() && (combination = completion.next()) != null) {
            List<String> key = key(combination);
            if (pairs.getCombs().get(n - 1).contains(key) || impossible.contains(key)) {
                continue;
            }
            List<Item> chosen = search(combination);
            if (chosen == null) {
                markImpossible(key);
                continue;
            }
            register(chosen);
            return chosen;
        }
        return null;
    }

    private boolean isEverythingCovered() {
        return pairs.size() + (long) impossible.size() >= maxUniquePairsExpected;
    }

    private void register(List<Item> row) {
        if (spreadSpentValues) {
            Set<List<String>> covered = pairs.getCombs().get(n - 1);
            PairsStorage.forEachCombination(
                    row,
                    n,
                    key -> {
                        if (!covered.contains(key)) {
                            for (String id : key) {
                                itemsById.get(id).remaining--;
                            }
                        }
                    });
            for (Item item : row) {
                item.uses++;
            }
        }
        pairs.addSequence(row);
        registeredRows.add(row);
    }

    private int countNewCombinations(List<Item> row) {
        Set<List<String>> covered = pairs.getCombs().get(n - 1);
        int[] count = new int[1];
        PairsStorage.forEachCombination(
                row,
                n,
                key -> {
                    if (!covered.contains(key)) {
                        count[0]++;
                    }
                });
        return count[0];
    }

    private void markImpossible(List<String> key) {
        if (impossible.add(key)) {
            for (String id : key) {
                itemsById.get(id).remaining--;
            }
        }
    }

    private void findImpossibleCombinations() {
        if (network.isEmpty()) {
            return;
        }
        CombinationCursor cursor = new CombinationCursor(itemMatrix, n);
        Item[] combination;
        while ((combination = cursor.next()) != null) {
            boolean constrained = false;
            for (int i = 0; i < combination.length && !constrained; i++) {
                constrained = combination[i] != null && network.isConstrained(i);
            }
            if (constrained && network.domainsFor(combination) == null) {
                markImpossible(key(combination));
            }
        }
    }

    private List<Item> search(Item[] pinned) {
        BitSet[] domains = network.domainsFor(pinned);
        return domains == null
                ? null
                : new RowSearch(weighting, network, pinned, domains).run();
    }

    private void addPreviouslyTested(Map<String, ?> row) {
        if (row == null) {
            droppedCount++;
            return;
        }

        Item[] pinned = new Item[itemMatrix.size()];
        int pinnedCount = 0;
        for (int i = 0; i < pinned.length; i++) {
            String name = parameters.names().get(i);
            if (!row.containsKey(name)) {
                continue;
            }
            Object value = row.get(name);
            for (Item item : itemMatrix.get(i)) {
                if (Objects.equals(item.value, value)) {
                    pinned[i] = item;
                    pinnedCount++;
                    break;
                }
            }
        }

        if (pinnedCount == 0) {
            droppedCount++;
            return;
        }
        if (pinnedCount < pinned.length) {
            pendingRows.add(new PendingRow(row, pinned));
            return;
        }

        List<Item> tested = Arrays.asList(pinned);
        if (network.domainsFor(pinned) == null || !previousRowIds.add(Item.ids(tested))) {
            droppedCount++;
        } else {
            register(tested);
            unchanged.add(parameters.toRow(tested, row));
        }
    }

    private static List<String> key(Item[] combination) {
        List<String> ids = new ArrayList<>();
        for (Item item : combination) {
            if (item != null) {
                ids.add(item.id);
            }
        }
        return List.copyOf(ids);
    }

    static long sumOfProducts(long[] sizes, int skip, int k) {
        long[] sums = new long[k + 1];
        sums[0] = 1;
        for (int i = 0; i < sizes.length; i++) {
            if (i == skip) {
                continue;
            }
            for (int j = k; j >= 1; j--) {
                sums[j] += sums[j - 1] * sizes[i];
            }
        }
        return sums[k];
    }
}