package allpairs;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/** Ein Parameter, dessen erlaubte Werte von Bedingungen über andere Parameter abhängen. */
public final class ConditionalValues {
    private static final class Branch {
        final List<String> parameters;
        final Predicate<? super Map<String, Object>> condition;
        final Set<Object> values;

        Branch(
                List<String> parameters,
                Predicate<? super Map<String, Object>> condition,
                Set<Object> values) {
            this.parameters = parameters;
            this.condition = condition;
            this.values = values;
        }
    }

    private final String name;
    private final List<Branch> branches;
    private final Set<Object> otherwise;

    private ConditionalValues(String name, List<Branch> branches, Set<Object> otherwise) {
        this.name = name;
        this.branches = branches;
        this.otherwise = otherwise;
    }

    public static Builder builder(String name) {
        return new Builder(Objects.requireNonNull(name, "name"));
    }

    public static final class Builder {
        private final String name;
        private final List<Branch> branches = new ArrayList<>();
        private Set<Object> otherwise;

        private Builder(String name) {
            this.name = name;
        }

        public Builder when(
                Collection<String> parameters,
                Predicate<? super Map<String, Object>> condition,
                Collection<?> values) {
            Objects.requireNonNull(condition, "condition");
            branches.add(
                    new Branch(
                            new ArrayList<>(new LinkedHashSet<>(parameters)),
                            condition,
                            nonEmpty(values)));
            return this;
        }

        public Builder otherwise(Collection<?> values) {
            this.otherwise = nonEmpty(values);
            return this;
        }

        public ConditionalValues build() {
            return new ConditionalValues(name, List.copyOf(branches), otherwise);
        }

        private static Set<Object> nonEmpty(Collection<?> values) {
            if (values == null || values.isEmpty()) {
                throw new IllegalArgumentException("a branch needs at least one value");
            }
            return new LinkedHashSet<>(values);
        }
    }

    public String name() {
        return name;
    }

    public ConditionalValues merge(ConditionalValues other) {
        Objects.requireNonNull(other, "other");
        if (!name.equals(other.name)) {
            throw new IllegalArgumentException(
                    "cannot merge conditional values of '" + name + "' and '" + other.name + "'");
        }
        List<Branch> merged = new ArrayList<>(branches);
        merged.addAll(other.branches);
        Set<Object> mergedOtherwise = null;
        if (otherwise != null || other.otherwise != null) {
            mergedOtherwise = new LinkedHashSet<>();
            if (otherwise != null) {
                mergedOtherwise.addAll(otherwise);
            }
            if (other.otherwise != null) {
                mergedOtherwise.addAll(other.otherwise);
            }
        }
        return new ConditionalValues(name, List.copyOf(merged), mergedOtherwise);
    }

    public List<Object> values() {
        Set<Object> all = new LinkedHashSet<>();
        for (Branch branch : branches) {
            all.addAll(branch.values);
        }
        if (otherwise != null) {
            all.addAll(otherwise);
        } else {
            all.add(null);
        }
        return Collections.unmodifiableList(new ArrayList<>(all));
    }

    public Constraint constraint() {
        Set<String> parameters = new LinkedHashSet<>();
        parameters.add(name);
        for (Branch branch : branches) {
            parameters.addAll(branch.parameters);
        }
        return Constraint.of(parameters, row -> isAllowed(row, row.get(name)));
    }

    private boolean isAllowed(Map<String, Object> row, Object value) {
        boolean anyMatch = false;
        for (Branch branch : branches) {
            Map<String, Object> inputs = new LinkedHashMap<>();
            for (String parameter : branch.parameters) {
                inputs.put(parameter, row.get(parameter));
            }
            if (branch.condition.test(inputs)) {
                if (branch.values.contains(value)) {
                    return true;
                }
                anyMatch = true;
            }
        }
        if (anyMatch) {
            return false;
        }
        return otherwise != null ? otherwise.contains(value) : value == null;
    }

    @Override
    public String toString() {
        return "ConditionalValues[" + name + "]";
    }
}
