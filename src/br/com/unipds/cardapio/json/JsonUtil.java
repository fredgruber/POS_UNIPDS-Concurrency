package br.com.unipds.cardapio.json;

import br.com.unipds.cardapio.model.ItemCardapio;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class JsonUtil {

    private JsonUtil() {
    }

    public static String toJson(ItemCardapio item) {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"id\":").append(item.id() == null ? "null" : item.id()).append(",");
        sb.append("\"nome\":").append(quote(item.nome())).append(",");
        sb.append("\"descricao\":").append(quote(item.descricao())).append(",");
        sb.append("\"categoria\":").append(quote(item.categoria())).append(",");
        sb.append("\"preco\":").append(item.preco().toPlainString());
        sb.append("}");
        return sb.toString();
    }

    public static String toJson(List<ItemCardapio> itens) {
        StringBuilder sb = new StringBuilder();
        sb.append("[");
        for (int i = 0; i < itens.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append(toJson(itens.get(i)));
        }
        sb.append("]");
        return sb.toString();
    }

    public static String totalToJson(int total) {
        return "{\"total\":" + total + "}";
    }

    public static String erroToJson(String mensagem) {
        return "{\"erro\":" + quote(mensagem == null ? "Erro inesperado" : mensagem) + "}";
    }

    public static String itemApagadoToJson(ItemCardapio item) {
        return "{\"mensagem\":\"Item apagado com sucesso.\",\"item\":" + toJson(item) + "}";
    }

    public static String itemPrecoAlteradoToJson(ItemCardapio item) {
        return "{\"mensagem\":\"Preço atualizado com sucesso.\",\"item\":" + toJson(item) + "}";
    }

    public record AlteracaoPreco(Long id, BigDecimal preco) {
    }

    public static Long parseId(String json) {
        Map<String, Object> fields = parseJsonObject(json);
        return extractId(fields.get("id"));
    }

    public static AlteracaoPreco parseAlteracaoPreco(String json) {
        Map<String, Object> fields = parseJsonObject(json);
        Long id = extractId(fields.get("id"));
        BigDecimal preco = extractPreco(fields.get("preco"));
        if (preco.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("O campo 'preco' deve ser um valor numérico não negativo.");
        }
        return new AlteracaoPreco(id, preco);
    }

    public static ItemCardapio parseItemCardapio(String json) {
        Map<String, Object> fields = parseJsonObject(json);

        Object nomeObj = fields.get("nome");
        if (!(nomeObj instanceof String nome) || nome.isBlank()) {
            throw new IllegalArgumentException("O campo 'nome' é obrigatório e deve ser uma string.");
        }

        String descricao = switch (fields.get("descricao")) {
            case null -> "";
            case String s -> s;
            default -> throw new IllegalArgumentException("O campo 'descricao' deve ser uma string.");
        };

        String categoria = switch (fields.get("categoria")) {
            case null -> "GERAL";
            case String s -> s;
            default -> throw new IllegalArgumentException("O campo 'categoria' deve ser uma string.");
        };

        BigDecimal preco = extractPreco(fields.get("preco"));

        return new ItemCardapio(null, nome, descricao, categoria, preco);
    }

    private static Map<String, Object> parseJsonObject(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException("Corpo JSON vazio ou ausente.");
        }
        return new JsonObjectParser(json).parseObject();
    }

    private static Long extractId(Object idObj) {
        return switch (idObj) {
            case BigDecimal bd -> {
                try {
                    long id = bd.longValueExact();
                    if (id <= 0) {
                        throw new IllegalArgumentException("O campo 'id' deve ser um número inteiro positivo.");
                    }
                    yield id;
                } catch (ArithmeticException e) {
                    throw new IllegalArgumentException("O campo 'id' deve ser um número inteiro válido.");
                }
            }
            case String s -> {
                try {
                    long id = Long.parseLong(s.trim());
                    if (id <= 0) {
                        throw new IllegalArgumentException("O campo 'id' deve ser um número inteiro positivo.");
                    }
                    yield id;
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("O campo 'id' deve ser um número inteiro válido.");
                }
            }
            case null, default -> throw new IllegalArgumentException("O campo 'id' é obrigatório e deve ser numérico.");
        };
    }

    private static BigDecimal extractPreco(Object precoObj) {
        return switch (precoObj) {
            case BigDecimal bd -> bd;
            case String s -> {
                try {
                    yield new BigDecimal(s.trim());
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("O campo 'preco' deve ser um número válido.");
                }
            }
            case null, default -> throw new IllegalArgumentException("O campo 'preco' é obrigatório e deve ser numérico.");
        };
    }

    private static String quote(String value) {
        if (value == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(value.length() + 2);
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    private static final class JsonObjectParser {
        private final String input;
        private int pos = 0;

        JsonObjectParser(String input) {
            this.input = input;
        }

        Map<String, Object> parseObject() {
            skipWhitespace();
            expect('{');
            skipWhitespace();

            Map<String, Object> map = new LinkedHashMap<>();
            if (peek('}')) {
                pos++;
                skipWhitespace();
                ensureEnd();
                return map;
            }

            while (true) {
                skipWhitespace();
                String key = parseString();
                skipWhitespace();
                expect(':');
                skipWhitespace();
                Object value = parseValue();
                map.put(key, value);
                skipWhitespace();

                if (peek(',')) {
                    pos++;
                } else if (peek('}')) {
                    pos++;
                    break;
                } else {
                    throw new IllegalArgumentException("JSON inválido próximo à posição " + pos);
                }
            }

            skipWhitespace();
            ensureEnd();
            return map;
        }

        private Object parseValue() {
            if (pos >= input.length()) {
                throw new IllegalArgumentException("Valor JSON inesperado no final da entrada.");
            }
            char c = input.charAt(pos);
            if (c == '"') {
                return parseString();
            }
            if (c == 'n' && input.startsWith("null", pos)) {
                pos += 4;
                return null;
            }
            if (c == 't' && input.startsWith("true", pos)) {
                pos += 4;
                return Boolean.TRUE;
            }
            if (c == 'f' && input.startsWith("false", pos)) {
                pos += 5;
                return Boolean.FALSE;
            }
            if (c == '-' || Character.isDigit(c)) {
                return parseNumber();
            }
            throw new IllegalArgumentException("Valor JSON não suportado na posição " + pos);
        }

        private String parseString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < input.length()) {
                char c = input.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    if (pos >= input.length()) {
                        throw new IllegalArgumentException("Escape JSON incompleto.");
                    }
                    char esc = input.charAt(pos++);
                    switch (esc) {
                        case '"', '\\', '/' -> sb.append(esc);
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (pos + 4 > input.length()) {
                                throw new IllegalArgumentException("Escape unicode inválido.");
                            }
                            String hex = input.substring(pos, pos + 4);
                            pos += 4;
                            try {
                                sb.append((char) Integer.parseInt(hex, 16));
                            } catch (NumberFormatException e) {
                                throw new IllegalArgumentException("Escape unicode inválido: \\u" + hex);
                            }
                        }
                        default -> throw new IllegalArgumentException("Caractere de escape inválido: \\" + esc);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("String JSON não fechada.");
        }

        private BigDecimal parseNumber() {
            int start = pos;
            if (input.charAt(pos) == '-') {
                pos++;
            }
            while (pos < input.length()) {
                char c = input.charAt(pos);
                if (Character.isDigit(c) || c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
                    pos++;
                } else {
                    break;
                }
            }
            String numStr = input.substring(start, pos);
            try {
                return new BigDecimal(numStr);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Número JSON inválido: " + numStr);
            }
        }

        private void skipWhitespace() {
            while (pos < input.length() && Character.isWhitespace(input.charAt(pos))) {
                pos++;
            }
        }

        private boolean peek(char expected) {
            return pos < input.length() && input.charAt(pos) == expected;
        }

        private void expect(char expected) {
            if (pos >= input.length() || input.charAt(pos) != expected) {
                throw new IllegalArgumentException("Esperado '" + expected + "' na posição " + pos);
            }
            pos++;
        }

        private void ensureEnd() {
            if (pos < input.length()) {
                throw new IllegalArgumentException("Conteúdo extra após o objeto JSON na posição " + pos);
            }
        }
    }
}
