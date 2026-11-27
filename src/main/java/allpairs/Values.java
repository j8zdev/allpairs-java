package allpairs;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Hilfsfunktionen für Wertelisten. */
public final class Values {
    private Values() {}

    @SafeVarargs
    public static List<Object> merge(Collection<?>... lists) {
        Set<Object> all = new LinkedHashSet<>();
        for (Collection<?> list : lists) {
            all.addAll(Objects.requireNonNull(list, "list"));
        }
        return Collections.unmodifiableList(new ArrayList<>(all));
    }
}
