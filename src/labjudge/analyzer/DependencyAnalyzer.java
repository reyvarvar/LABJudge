package labjudge.analyzer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import labjudge.model.JavaType;

public final class DependencyAnalyzer {
    public static String summarize(List<JavaType> types) {
        var edges = new TreeMap<String, Set<String>>();
        for (var type : types) {
            var targets = new TreeSet<String>();
            for (var target : types) if (type != target && (refers(type.parents(), target.name())
                    || refers(type.dependencies(), target.name()))) targets.add(target.name());
            edges.put(type.name(), targets);
        }
        var seen = new HashSet<String>();
        var active = new LinkedHashSet<String>();
        var cycles = new TreeSet<String>();
        for (String type : edges.keySet()) visit(type, edges, seen, active, cycles);
        var coupling = new PriorityQueue<Map.Entry<String, Set<String>>>(
                Comparator.<Map.Entry<String, Set<String>>>comparingInt(e -> e.getValue().size()).reversed()
                        .thenComparing(Map.Entry::getKey));
        coupling.addAll(edges.entrySet());
        var result = new StringBuilder("Circular dependencies\n");
        result.append(cycles.isEmpty() ? "None detected\n" : String.join("\n", cycles) + "\n");
        result.append("\nOutgoing coupling\n");
        while (!coupling.isEmpty()) {
            var entry = coupling.remove();
            result.append(entry.getKey()).append("  ").append(entry.getValue().size()).append('\n');
        }
        return result.toString();
    }

    private static void visit(String type, Map<String, Set<String>> edges, Set<String> seen,
                              Set<String> active, Set<String> cycles) {
        if (active.contains(type)) {
            var chain = new ArrayList<>(active);
            cycles.add(String.join(" → ", chain.subList(chain.indexOf(type), chain.size())) + " → " + type);
            return;
        }
        if (!seen.add(type)) return;
        active.add(type);
        for (String target : edges.get(type)) visit(target, edges, seen, active, cycles);
        active.remove(type);
    }

    private static boolean refers(Set<String> references, String name) {
        for (String reference : references) {
            if (Arrays.stream(reference.split("[^\\p{javaJavaIdentifierPart}.$]+"))
                    .anyMatch(value -> value.equals(name) || value.equals(shortName(name)))) return true;
        }
        return false;
    }
    private static String shortName(String name) { return name.substring(name.lastIndexOf('.') + 1); }
}
