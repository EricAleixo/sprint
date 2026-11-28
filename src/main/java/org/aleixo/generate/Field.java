package org.aleixo.generate;

import org.aleixo.cli.UsageException;

import java.util.Set;

/**
 * Campo no estilo Rails: {@code nome:tipo}. Sufixo {@code ?} no tipo = opcional; {@code :unique} = único.
 * Ex.: {@code price:decimal}, {@code bio:text?}, {@code email:string:unique}.
 */
public record Field(String name, String column, FieldType type, boolean required, boolean unique) {

    private static final Set<String> JAVA_KEYWORDS = Set.of(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue",
            "default", "do", "double", "else", "enum", "extends", "final", "finally", "float", "for", "goto", "if",
            "implements", "import", "instanceof", "int", "interface", "long", "native", "new", "package", "private",
            "protected", "public", "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
            "throw", "throws", "transient", "try", "void", "volatile", "while", "id");

    public static Field parse(String raw) {
        String[] parts = raw.strip().split(":");
        Names n = Names.of(parts[0]);
        if (n.isEmpty()) throw new UsageException("Campo inválido: '" + raw + "'. Use nome:tipo (ex.: price:decimal).");
        String name = n.camel();
        if (Character.isDigit(name.charAt(0)) || JAVA_KEYWORDS.contains(name)) {
            throw new UsageException("'" + name + "' não pode ser nome de campo (palavra reservada do Java ou o id automático).");
        }
        String typeToken = parts.length > 1 ? parts[1] : "string";
        boolean required = true;
        if (typeToken.endsWith("?")) {
            required = false;
            typeToken = typeToken.substring(0, typeToken.length() - 1);
        }
        FieldType type = FieldType.parse(typeToken);
        if (type == null) {
            throw new UsageException("Tipo desconhecido '" + typeToken + "' no campo '" + parts[0] + "'. Tipos: " + FieldType.allNames() + ".");
        }
        boolean unique = false;
        for (int i = 2; i < parts.length; i++) {
            String flag = parts[i];
            if (flag.endsWith("?")) {
                required = false;
                flag = flag.substring(0, flag.length() - 1);
            }
            if (flag.equalsIgnoreCase("unique")) unique = true;
            else if (!flag.isEmpty()) throw new UsageException("Modificador desconhecido ':" + flag + "' (use ':unique').");
        }
        return new Field(name, n.snake(), type, required, unique);
    }

    public String pascal() {
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}
