public class Bad {
    public String state;

    public boolean check(String label) {
        try {
            return label == "ready"; // TODO use value equality
        } catch (Exception ignored) {
        }
        return false;
    }
}
