package allpairs;

import java.util.Map;

record PendingRow(Map<String, ?> previous, Item[] pinned) {}
