package allpairs;

import java.util.Map;

/** Wählt den Wert eines Parameters an Stellen, an denen er für die Abdeckung keine Rolle spielt. */
@FunctionalInterface
public interface Distribution<T> {
    T choose(Map<T, Integer> frequencies);

    @SuppressWarnings("unchecked")
    static <T> Distribution<T> balanced() {
        return (Distribution<T>) Distributions.BALANCED;
    }

    static <T> Distribution<T> preferred(T value) {
        return new Distributions.Preferred<>(value);
    }

    @SuppressWarnings("unchecked")
    static <T> Distribution<T> none() {
        return (Distribution<T>) Distributions.NONE;
    }
}
