import java.util.ArrayList;
import java.util.List;

public final class Good {
    private final List<String> names = new ArrayList<>();

    public void add(String name) {
        if (!name.isBlank()) names.add(name.strip());
    }

    public List<String> names() {
        return List.copyOf(names);
    }
}
