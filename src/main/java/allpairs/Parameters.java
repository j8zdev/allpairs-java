package allpairs;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

final class Parameters {
    private final List<String> names;
    private final Map<String, Integer> index = new HashMap<>();
    private final List<Computed> computed;
    private final Map<String, Computed> computedByName = new HashMap<>();
    private final Map<String, Set<Integer>> computedScopes = new HashMap<>();
    private final List<String> passThrough;

    Parameters(Collection<String> names, List<Computed> computed, List<String> passThrough) {
        this.names = Collections.unmodifiableList(new ArrayList<>(names));
        for (int i = 0; i < this.names.size(); i++) {
            index.put(this.names.get(i), i);
        }
        this.computed = List.copyOf(computed);
        this.passThrough = passThrough;
        for (Computed c : this.computed) {
            if (index.containsKey(c.name()) || computedByName.put(c.name(), c) != null) {
                throw new IllegalArgumentException(
                        "computed parameter '" + c.name() + "' is defined more than once");
            }
        }
        for (String name : passThrough) {
            if (index.containsKey(name) || computedByName.containsKey(name)) {
                throw new IllegalArgumentException(
                        "pass-through name '" + name + "' is also a parameter");
            }
        }
        for (Computed c : this.computed) {
            resolveScope(c.name(), new ArrayList<>());
        }
    }

    List<String> names() {
        return names;
    }

    Set<Integer> scopeOf(String name) {
        Integer i = index.get(name);
        return i != null ? Set.of(i) : computedScopes.get(name);
    }

    private Set<Integer> resolveScope(String name, List<String> path) {
        Set<Integer> known = computedScopes.get(name);
        if (known != null) {
            return known;
        }
        if (path.contains(name)) {
            throw new IllegalArgumentException(
                    "computed parameters depend on each other: " + path + " -> " + name);
        }
        path.add(name);
        Set<Integer> scope = new TreeSet<>();
        for (String input : computedByName.get(name).inputs()) {
            if (index.containsKey(input)) {
                scope.add(index.get(input));
            } else if (computedByName.containsKey(input)) {
                scope.addAll(resolveScope(input, path));
            } else {
                throw new IllegalArgumentException(
                        "computed parameter '" + name + "' refers to unknown parameter '"
                                + input + "'");
            }
        }
        path.remove(path.size() - 1);
        computedScopes.put(name, scope);
        return scope;
    }

    Object valueOf(String name, Item[] row) {
        Integer i = index.get(name);
        if (i != null) {
            return row[i].value;
        }
        Computed c = computedByName.get(name);
        Map<String, Object> inputs = new LinkedHashMap<>();
        for (String input : c.inputs()) {
            inputs.put(input, valueOf(input, row));
        }
        try {
            return c.apply(inputs);
        } catch (RuntimeException e) {
            throw new IllegalStateException(
                    "computed parameter '" + name + "' cannot be calculated from " + inputs, e);
        }
    }

    Map<String, Object> toRow(List<Item> items, Map<String, ?> previous) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (String name : passThrough) {
            row.put(name, previous == null ? null : previous.get(name));
        }
        for (int i = 0; i < items.size(); i++) {
            row.put(names.get(i), items.get(i).value);
        }
        if (!computed.isEmpty()) {
            Item[] array = items.toArray(new Item[0]);
            for (Computed c : computed) {
                row.put(c.name(), valueOf(c.name(), array));
            }
        }
        return Collections.unmodifiableMap(row);
    }
}
