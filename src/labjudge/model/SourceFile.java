package labjudge.model;

import java.net.URI;
import javax.tools.SimpleJavaFileObject;

public final class SourceFile extends SimpleJavaFileObject {
    private final String name;
    private final String code;
    public SourceFile(String name, String code) {
        super(sourceUri(name), Kind.SOURCE);
        this.name = name;
        this.code = code;
    }

    public String code() { return code; }

    @Override public CharSequence getCharContent(boolean ignoreEncodingErrors) { return code; }
    @Override public String getName() { return name; }
    @Override public boolean isNameCompatible(String simpleName, Kind kind) {
        return kind == Kind.SOURCE && (name.equals(simpleName + ".java")
                || name.replace('\\', '/').endsWith("/" + simpleName + ".java"));
    }

    private static URI sourceUri(String name) {
        try {
            return new URI("mem", null, "/" + name.replace('\\', '/'), null);
        } catch (java.net.URISyntaxException ex) {
            throw new IllegalArgumentException("Invalid source path: " + name, ex);
        }
    }
}
