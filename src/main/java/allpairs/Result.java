package allpairs;

import java.util.List;
import java.util.Map;

/**
 * Die erzeugte Testsuite. {@code rows} enthält erst die unveränderten bereits getesteten
 * Testfälle, dann die vervollständigten, dann die neu erzeugten.
 */
public record Result(
        List<Map<String, Object>> rows,
        int unchangedCount,
        int changedCount,
        int generatedCount,
        int droppedCount) {}
