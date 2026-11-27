package allpairs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;

final class RowSearch {
    private final Weighting weighting;
    private final ConstraintNetwork network;
    private final Item[] current;
    private BitSet[] domains;

    private final int[] variable;
    private final List<List<Item>> candidates;
    private final int[] position;
    private final BitSet[][] before;

    RowSearch(Weighting weighting, ConstraintNetwork network, Item[] pinned, BitSet[] domains) {
        this.weighting = weighting;
        this.network = network;
        this.current = pinned.clone();
        this.domains = domains;
        int openCount = 0;
        for (Item item : pinned) {
            if (item == null) {
                openCount++;
            }
        }
        this.variable = new int[openCount];
        this.candidates = new ArrayList<>(Collections.nCopies(openCount, null));
        this.position = new int[openCount];
        this.before = new BitSet[openCount][];
    }

    List<Item> run() {
        int depth = 0;
        boolean forward = true;
        while (depth >= 0 && depth < variable.length) {
            if (forward) {
                open(depth);
            } else {
                position[depth]++;
            }
            forward = place(depth);
            depth = forward ? depth + 1 : backtrack(depth);
        }
        return depth < 0 ? null : Arrays.asList(current);
    }

    private void open(int depth) {
        int i = nextParameter();
        variable[depth] = i;
        List<Item> sorted = weighting.sort(current, i);
        if (!network.isEmpty()) {
            List<Item> possible = new ArrayList<>();
            for (Item item : sorted) {
                if (domains[i].get(item.index)) {
                    possible.add(item);
                }
            }
            sorted = possible;
        }
        candidates.set(depth, sorted);
        position[depth] = 0;
        before[depth] = domains;
    }

    private int nextParameter() {
        int first = -1;
        int narrowest = -1;
        int fewest = Integer.MAX_VALUE;
        for (int i = 0; i < current.length; i++) {
            if (current[i] != null) {
                continue;
            }
            if (first < 0) {
                first = i;
            }
            int possible = domains[i].cardinality();
            if (network.isNarrowed(i, domains[i]) && possible < fewest) {
                narrowest = i;
                fewest = possible;
            }
        }
        return narrowest >= 0 ? narrowest : first;
    }

    private boolean place(int depth) {
        List<Item> options = candidates.get(depth);
        for (; position[depth] < options.size(); position[depth]++) {
            Item item = options.get(position[depth]);
            if (accepts(depth, item)) {
                current[variable[depth]] = item;
                return true;
            }
        }
        return false;
    }

    private boolean accepts(int depth, Item item) {
        if (network.isEmpty()) {
            return true;
        }
        BitSet[] narrowed = ConstraintNetwork.copyOf(before[depth]);
        if (!network.assign(narrowed, item)) {
            return false;
        }
        domains = narrowed;
        return true;
    }

    private int backtrack(int depth) {
        int stuck = variable[depth];
        int target = depth - 1;
        while (target >= 0 && !network.areConnected(variable[target], stuck)) {
            current[variable[target]] = null;
            target--;
        }
        if (target >= 0) {
            current[variable[target]] = null;
        }
        return target;
    }
}
