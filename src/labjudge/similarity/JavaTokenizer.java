package labjudge.similarity;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public final class JavaTokenizer {
    private static final Pattern TOKEN = Pattern.compile(
            "/\\*[\\s\\S]*?\\*/|//[^\\r\\n]*|\"\"\"[\\s\\S]*?\"\"\"|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|"
            + "\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*|\\d[\\w.]*|[^\\s]");
    private static final Set<String> KEYWORDS = Set.of(("abstract assert boolean break byte case catch char class "
            + "const continue default do double else enum extends final finally float for goto if implements "
            + "import instanceof int interface long native new package private protected public return short "
            + "static strictfp super switch synchronized this throw throws transient try void volatile while "
            + "true false null record sealed permits var yield").split(" "));

    public static List<String> tokens(String code) {
        var matcher = TOKEN.matcher(code);
        var tokens = new ArrayList<String>();
        while (matcher.find()) {
            String token = matcher.group();
            if (token.startsWith("//") || token.startsWith("/*")) continue;
            if (Character.isJavaIdentifierStart(token.codePointAt(0)) && !KEYWORDS.contains(token)) token = "$id";
            tokens.add(token);
        }
        return tokens;
    }
}
