package allpairs;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

/** Ein Parameter, der aus anderen Parametern berechnet wird. */
public final class Computed {
    private static final class Case {
        final List<String> inputs;
        final Predicate<? super Map<String, Object>> condition;
        final Function<? super Map<String, Object>, ?> function;

        Case(
                Collection<String> inputs,
                Predicate<? super Map<String, Object>> condition,
                Function<? super Map<String, Object>, ?> function) {
            this.inputs = new ArrayList<>(new LinkedHashSet<>(Objects.requireNonNull(inputs, "inputs")));
            this.condition = condition;
            this.function = Objects.requireNonNull(function, "function");
        }

        Map<String, Object> select(Map<String, Object> values) {
            Map<String, Object> selected = new LinkedHashMap<>();
            for (String input : inputs) {
                selected.put(input, values.get(input));
            }
            return selected;
        }
    }

    private final String name;
    private final List<Case> cases;
    private final Case otherwise;
    private final List<String> inputs;

    private Computed(String name, List<Case> cases, Case otherwise) {
        this.name = name;
        this.cases = cases;
        this.otherwise = otherwise;
        LinkedHashSet<String> all = new LinkedHashSet<>();
        for (Case c : cases) {
            all.addAll(c.inputs);
        }
        if (otherwise != null) {
            all.addAll(otherwise.inputs);
        }
        this.inputs = Collections.unmodifiableList(new ArrayList<>(all));
    }

    public static Computed of(
            String name,
            Collection<String> inputs,
            Function<? super Map<String, Object>, ?> function) {
        Objects.requireNonNull(name, "name");
        return new Computed(name, List.of(), new Case(inputs, null, function));
    }

    public static Builder builder(String name) {
        return new Builder(Objects.requireNonNull(name, "name"));
    }

    public static final class Builder {
        private final String name;
        private final List<Case> cases = new ArrayList<>();
        private Case otherwise;

        private Builder(String name) {
            this.name = name;
        }

        public Builder when(
                Collection<String> inputs,
                Predicate<? super Map<String, Object>> condition,
                Function<? super Map<String, Object>, ?> function) {
            cases.add(new Case(inputs, Objects.requireNonNull(condition, "condition"), function));
            return this;
        }

        public Builder otherwise(
                Collection<String> inputs, Function<? super Map<String, Object>, ?> function) {
            this.otherwise = new Case(inputs, null, function);
            return this;
        }

        public Computed build() {
            return new Computed(name, List.copyOf(cases), otherwise);
        }
    }

    public Computed merge(Computed other) {
        Objects.requireNonNull(other, "other");
        if (!name.equals(other.name)) {
            throw new IllegalArgumentException(
                    "cannot merge computed parameters '" + name + "' and '" + other.name + "'");
        }
        List<Case> merged = new ArrayList<>(cases);
        merged.addAll(other.cases);
        return new Computed(
                name, List.copyOf(merged), otherwise != null ? otherwise : other.otherwise);
    }

    public String name() {
        return name;
    }

    public List<String> inputs() {
        return inputs;
    }

    Object apply(Map<String, Object> values) {
        for (Case c : cases) {
            Map<String, Object> selected = c.select(values);
            if (c.condition.test(selected)) {
                return c.function.apply(selected);
            }
        }
        return otherwise == null ? null : otherwise.function.apply(otherwise.select(values));
    }

    @Override
    public String toString() {
        return "Computed[" + name + " <- " + inputs + "]";
    }
}
