package allpairs;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/** Eine Regel über benannte Parameter, die jeder Testfall erfüllen muss. */
public final class Constraint {
    private final List<String> parameters;
    private final Predicate<? super Map<String, Object>> predicate;

    private Constraint(List<String> parameters, Predicate<? super Map<String, Object>> predicate) {
        this.parameters = parameters;
        this.predicate = predicate;
    }

    public static Constraint of(
            Collection<String> parameters, Predicate<? super Map<String, Object>> predicate) {
        Objects.requireNonNull(parameters, "parameters");
        Objects.requireNonNull(predicate, "predicate");
        List<String> names = new ArrayList<>(new LinkedHashSet<>(parameters));
        if (names.isEmpty()) {
            throw new IllegalArgumentException("a constraint must name at least one parameter");
        }
        return new Constraint(Collections.unmodifiableList(names), predicate);
    }

    public List<String> parameters() {
        return parameters;
    }

    boolean test(Map<String, Object> values) {
        return predicate.test(values);
    }

    @Override
    public String toString() {
        return "Constraint" + parameters;
    }
}
