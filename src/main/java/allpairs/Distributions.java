package allpairs;

import java.util.Map;

final class Distributions {
    private Distributions() {}

    static final Distribution<Object> BALANCED =
            new Distribution<>() {
                @Override
                public Object choose(Map<Object, Integer> frequencies) {
                    Map.Entry<Object, Integer> least = null;
                    for (Map.Entry<Object, Integer> entry : frequencies.entrySet()) {
                        if (least == null || entry.getValue() < least.getValue()) {
                            least = entry;
                        }
                    }
                    return least.getKey();
                }

                @Override
                public String toString() {
                    return "balanced";
                }
            };

    static final Distribution<Object> NONE =
            new Distribution<>() {
                @Override
                public Object choose(Map<Object, Integer> frequencies) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public String toString() {
                    return "none";
                }
            };

    record Preferred<T>(T value) implements Distribution<T> {
        @Override
        @SuppressWarnings("unchecked")
        public T choose(Map<T, Integer> frequencies) {
            if (frequencies.containsKey(value)) {
                return value;
            }
            return (T) BALANCED.choose((Map<Object, Integer>) (Map<?, ?>) frequencies);
        }

        @Override
        public String toString() {
            return "preferred(" + value + ")";
        }
    }
}
