package allpairs;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SequencedMap;

/** Konfiguriert einen Generator; {@link #generate()} erzeugt die Testsuite. */
public final class AllPairsBuilder {
    final SequencedMap<String, ? extends List<?>> parameters;
    List<Constraint> constraints = List.of();
    List<? extends Map<String, ?>> previouslyTested;
    int n = 2;
    final Map<String, Distribution<?>> distributions = new LinkedHashMap<>();
    List<Computed> computed = List.of();
    List<String> passThrough = List.of();

    AllPairsBuilder(SequencedMap<String, ? extends List<?>> parameters) {
        this.parameters = Objects.requireNonNull(parameters, "parameters");
    }

    public AllPairsBuilder constraints(List<Constraint> constraints) {
        this.constraints = Objects.requireNonNull(constraints, "constraints");
        return this;
    }

    public AllPairsBuilder computed(List<Computed> computed) {
        this.computed = Objects.requireNonNull(computed, "computed");
        return this;
    }

    public AllPairsBuilder previouslyTested(List<? extends Map<String, ?>> previouslyTested) {
        this.previouslyTested = previouslyTested;
        return this;
    }

    public AllPairsBuilder passThrough(List<String> names) {
        this.passThrough = List.copyOf(new LinkedHashSet<>(names));
        return this;
    }

    public AllPairsBuilder n(int n) {
        this.n = n;
        return this;
    }

    public <T> AllPairsBuilder distribution(String parameter, Distribution<T> distribution) {
        distributions.put(
                Objects.requireNonNull(parameter, "parameter"),
                Objects.requireNonNull(distribution, "distribution"));
        return this;
    }

    public AllPairsBuilder distributions(Map<String, ? extends Distribution<?>> distributions) {
        distributions.forEach(this::distribution);
        return this;
    }

    public Result generate() {
        return new AllPairs(this).run();
    }
}
