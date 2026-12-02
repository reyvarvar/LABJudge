package labjudge.model;

import java.util.List;
import java.util.Set;

public record JavaType(String name, String kind, String file, long line, List<String> members,
            Set<String> parents, Set<String> dependencies) {}
