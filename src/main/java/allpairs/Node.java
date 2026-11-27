package allpairs;

import java.util.HashSet;
import java.util.Set;

final class Node {
    final String id;
    int counter;
    final Set<String> in = new HashSet<>();
    final Set<String> out = new HashSet<>();

    Node(String id) {
        this.id = id;
    }
}
