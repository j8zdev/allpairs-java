package allpairs;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

final class ConstraintNetwork {
    private static final long MAX_SUPPORT_CHECKS = 4096;
    private static final int MAX_CACHED_RESULTS = 200_000;

    private final List<Constraint> constraints;
    private final Parameters parameters;
    private final List<List<Item>> itemMatrix;
    private final int[][] scopes;
    private final List<Map<List<Item>, Boolean>> results = new ArrayList<>();
    private final int[][] constraintsOfParameter;
    private final int[] component;
    private final Item[] scratchRow;
    private BitSet[] baseDomains;
    private boolean unsatisfiable;

    ConstraintNetwork(
            List<Constraint> constraints, Parameters parameters, List<List<Item>> itemMatrix) {
        this.constraints = List.copyOf(constraints);
        this.parameters = parameters;
        this.itemMatrix = itemMatrix;
        int width = itemMatrix.size();
        this.scopes = new int[this.constraints.size()][];
        this.component = new int[width];
        this.scratchRow = new Item[width];

        List<List<Integer>> ofParameter = new ArrayList<>();
        for (int i = 0; i < width; i++) {
            ofParameter.add(new ArrayList<>());
            component[i] = i;
        }
        for (int c = 0; c < this.constraints.size(); c++) {
            int[] scope = scopeOf(this.constraints.get(c));
            scopes[c] = scope;
            results.add(new HashMap<>());
            for (int index : scope) {
                ofParameter.get(index).add(c);
                mergeComponents(component[index], component[scope[0]]);
            }
        }
        this.constraintsOfParameter = new int[width][];
        for (int i = 0; i < width; i++) {
            constraintsOfParameter[i] =
                    ofParameter.get(i).stream().mapToInt(Integer::intValue).toArray();
        }
    }

    private int[] scopeOf(Constraint constraint) {
        Set<Integer> indexes = new TreeSet<>();
        for (String name : constraint.parameters()) {
            Set<Integer> scope = parameters.scopeOf(name);
            if (scope == null) {
                throw new IllegalArgumentException(
                        "constraint refers to unknown parameter '" + name + "'");
            }
            indexes.addAll(scope);
        }
        return indexes.stream().mapToInt(Integer::intValue).toArray();
    }

    private void mergeComponents(int from, int to) {
        for (int i = 0; from != to && i < component.length; i++) {
            if (component[i] == from) {
                component[i] = to;
            }
        }
    }

    boolean isEmpty() {
        return constraints.isEmpty();
    }

    boolean isConstrained(int parameter) {
        return constraintsOfParameter[parameter].length > 0;
    }

    boolean areConnected(int parameter, int other) {
        return component[parameter] == component[other];
    }

    boolean isNarrowed(int parameter, BitSet domain) {
        return domain.cardinality() < baseDomains[parameter].cardinality();
    }

    boolean satisfiesConstraintsOf(int parameter, Item[] row) {
        for (int c : constraintsOfParameter[parameter]) {
            if (!satisfies(row, c)) {
                return false;
            }
        }
        return true;
    }

    static BitSet[] copyOf(BitSet[] domains) {
        BitSet[] copy = new BitSet[domains.length];
        for (int i = 0; i < domains.length; i++) {
            copy[i] = (BitSet) domains[i].clone();
        }
        return copy;
    }

    void propagateInitially() {
        int width = itemMatrix.size();
        baseDomains = new BitSet[width];
        for (int i = 0; i < width; i++) {
            baseDomains[i] = new BitSet();
            baseDomains[i].set(0, itemMatrix.get(i).size());
        }
        Deque<Integer> queue = new ArrayDeque<>();
        boolean[] queued = new boolean[constraints.size()];
        for (int c = 0; c < constraints.size(); c++) {
            if (scopes[c].length == 0 && !satisfies(scratchRow, c)) {
                unsatisfiable = true;
            }
            queue.add(c);
            queued[c] = true;
        }
        if (!propagate(baseDomains, queue, queued)) {
            unsatisfiable = true;
        }
    }

    BitSet[] domainsFor(Item[] pinned) {
        if (unsatisfiable) {
            return null;
        }
        if (constraints.isEmpty()) {
            return baseDomains;
        }
        BitSet[] domains = copyOf(baseDomains);
        Deque<Integer> queue = new ArrayDeque<>();
        boolean[] queued = new boolean[constraints.size()];
        for (Item item : pinned) {
            if (item != null && !fix(domains, item, queue, queued)) {
                return null;
            }
        }
        return propagate(domains, queue, queued) ? domains : null;
    }

    boolean assign(BitSet[] domains, Item item) {
        Deque<Integer> queue = new ArrayDeque<>();
        boolean[] queued = new boolean[constraints.size()];
        return fix(domains, item, queue, queued) && propagate(domains, queue, queued);
    }

    private boolean fix(BitSet[] domains, Item item, Deque<Integer> queue, boolean[] queued) {
        BitSet domain = domains[item.parameter];
        if (!domain.get(item.index)) {
            return false;
        }
        domain.clear();
        domain.set(item.index);
        for (int c : constraintsOfParameter[item.parameter]) {
            if (!queued[c]) {
                queued[c] = true;
                queue.add(c);
            }
        }
        return true;
    }

    private boolean propagate(BitSet[] domains, Deque<Integer> queue, boolean[] queued) {
        while (!queue.isEmpty()) {
            int c = queue.poll();
            queued[c] = false;
            int[] scope = scopes[c];
            long combinations = 1;
            for (int index : scope) {
                combinations *= domains[index].cardinality();
                if (combinations > MAX_SUPPORT_CHECKS) {
                    break;
                }
            }
            if (scope.length == 0 || combinations > MAX_SUPPORT_CHECKS) {
                continue;
            }

            int[][] values = new int[scope.length][];
            BitSet[] supported = new BitSet[scope.length];
            for (int j = 0; j < scope.length; j++) {
                values[j] = domains[scope[j]].stream().toArray();
                supported[j] = new BitSet();
            }
            int[] at = new int[scope.length];
            try {
                while (true) {
                    for (int j = 0; j < scope.length; j++) {
                        scratchRow[scope[j]] = itemMatrix.get(scope[j]).get(values[j][at[j]]);
                    }
                    if (satisfies(scratchRow, c)) {
                        for (int j = 0; j < scope.length; j++) {
                            supported[j].set(values[j][at[j]]);
                        }
                    }
                    int j = scope.length - 1;
                    while (j >= 0 && ++at[j] == values[j].length) {
                        at[j] = 0;
                        j--;
                    }
                    if (j < 0) {
                        break;
                    }
                }
            } finally {
                for (int index : scope) {
                    scratchRow[index] = null;
                }
            }

            for (int j = 0; j < scope.length; j++) {
                if (supported[j].cardinality() == values[j].length) {
                    continue;
                }
                if (supported[j].isEmpty()) {
                    return false;
                }
                domains[scope[j]] = supported[j];
                for (int other : constraintsOfParameter[scope[j]]) {
                    if (other != c && !queued[other]) {
                        queued[other] = true;
                        queue.add(other);
                    }
                }
            }
        }
        return true;
    }

    private boolean satisfies(Item[] current, int c) {
        int[] scope = scopes[c];
        for (int index : scope) {
            if (current[index] == null) {
                return true;
            }
        }
        Item[] key = new Item[scope.length];
        for (int j = 0; j < scope.length; j++) {
            key[j] = current[scope[j]];
        }
        Map<List<Item>, Boolean> cache = results.get(c);
        Boolean result = cache.get(Arrays.asList(key));
        if (result == null) {
            Map<String, Object> values = new LinkedHashMap<>();
            for (String name : constraints.get(c).parameters()) {
                values.put(name, parameters.valueOf(name, current));
            }
            result = constraints.get(c).test(values);
            if (cache.size() < MAX_CACHED_RESULTS) {
                cache.put(Arrays.asList(key), result);
            }
        }
        return result;
    }
}
