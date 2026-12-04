package gg.itzkatze.katze.luckyjump.loot.legacy;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LegacyLuckyBlockParser {

    private static final List<String> TABLES = List.of("drops.txt", "sword_drops.txt", "bow_drops.txt", "potion_drops.txt");
    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");
    private static final Pattern JOINED_CHANCE_LUCK = Pattern.compile("(chance=[-+]?\\d+(?:\\.\\d+)?)(luck=[-+]?\\d+)");
    private static final Pattern JOINED_ACTION_LUCK = Pattern.compile("(?<=\\))\\s*(luck=[-+]?\\d+)$");
    private static final Pattern GROUP_PREFIX = Pattern.compile("group(?::(#rand\\([^()]+\\)|[^:()]+):?)?\\(");
    private static final Pattern FIELD_NAME = Pattern.compile("[A-Za-z_][A-Za-z_0-9]*");
    private static final Pattern QUOTED_ESCAPE = Pattern.compile("\\\\([\\\"\\\\])");
    private static final Pattern ESCAPED_COMMAND_WRAPPER = Pattern.compile("(\\btype=command,\\s*ID=)\\\\\"([^\"\\\\]+)\\\\\"(?=\\s*[,;)@]|$)");
    private static final Pattern OPEN_ITEM_ID = Pattern.compile("(?<=\\bID=)\"([a-zA-Z0-9_.:-]+)(?=,\\s*(?:NBTTag|damage|Damage|amount)=)");
    private static final Pattern WISH_MESSAGE = Pattern.compile("(Drops=\\[\"group\\(type=message,ID=)\"([^\"\\\\]+)\"(?=;)");
    private static final Pattern SECTION_HEADER = Pattern.compile("\\\\?\\s*\\[={2,}[^=\\[\\]]+={2,}]\\s*/?");

    private LegacyLuckyBlockParser() {}

    public record Catalog(int version, Map<String, List<Drop>> tables, List<Issue> issues) {}

    public record Drop(String id, int line, int lastLine, Integer luck, BigDecimal chance, Action action) {}

    public record Action(String type, Map<String, String> fields, List<Action> children) {}

    public record Issue(String file, int line, int lastLine, String message, String source) {}

    record BlockTable(List<Drop> drops, List<Issue> issues) {}

    static BlockTable parseBlockTable(byte[] source) throws IOException {
        List<Issue> issues = new ArrayList<>();
        return new BlockTable(parseTable("drops.txt", decodeLines(source), issues), List.copyOf(issues));
    }

    static List<String> decodeLines(byte[] source) throws CharacterCodingException {
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(source)).toString();
        } catch (CharacterCodingException exception) {
            text = WINDOWS_1252.newDecoder().decode(ByteBuffer.wrap(source)).toString();
        }
        return text.lines().toList();
    }

    public static Catalog parse(Path directory) throws IOException {
        Map<String, List<Drop>> tables = new LinkedHashMap<>();
        List<Issue> issues = new ArrayList<>();
        for (String file : TABLES) {
            Path path = directory.resolve(file);
            if (!file.equals("drops.txt") && Files.notExists(path)) continue;
            tables.put(file, parseTable(file, decodeLines(Files.readAllBytes(path)), issues));
        }
        return new Catalog(1, Collections.unmodifiableMap(tables), List.copyOf(issues));
    }

    private static List<Drop> parseTable(String file, List<String> lines, List<Issue> issues) {
        List<Drop> drops = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index).strip();
            if (index == 0 && line.startsWith("\uFEFF")) line = line.substring(1).stripLeading();
            if (line.isEmpty() || line.startsWith("/") || SECTION_HEADER.matcher(line).matches()) continue;
            int firstLine = index + 1;
            StringBuilder entry = new StringBuilder();
            while (line.endsWith("\\") && index + 1 < lines.size()) {
                entry.append(line, 0, line.length() - 1);
                line = lines.get(++index).strip();
            }
            entry.append(line);
            int lastLine = index + 1;
            try {
                if (line.endsWith("\\")) throw new IllegalArgumentException("Unfinished line continuation");
                String raw = entry.toString();
                try {
                    drops.add(parseDrop(file, firstLine, lastLine, raw));
                } catch (IllegalArgumentException exception) {
                    String repaired = repairDelimiters(repairQuotes(raw));
                    if (raw.equals(repaired)) throw exception;
                    drops.add(parseDrop(file, firstLine, lastLine, repaired));
                }
            } catch (IllegalArgumentException exception) {
                String source = String.join("\n", lines.subList(firstLine - 1, lastLine));
                issues.add(new Issue(file, firstLine, lastLine, exception.getMessage(), source));
            }
        }
        return List.copyOf(drops);
    }

    private static Drop parseDrop(String file, int line, int lastLine, String entry) {
        List<String> parts = split(entry, '@');
        List<String> options = new ArrayList<>();
        String action = parts.getFirst().strip();
        Matcher joinedAction = JOINED_ACTION_LUCK.matcher(action);
        if (joinedAction.find()) {
            options.add(joinedAction.group(1));
            action = action.substring(0, joinedAction.start());
        }
        for (String part : parts.subList(1, parts.size())) {
            // Some legacy rows join these options without a separating @.
            String option = part.strip().replaceFirst("[,;]$", "").replaceFirst("^(?:cance|change|chanche)=", "chance=");
            Matcher joined = JOINED_CHANCE_LUCK.matcher(option);
            if (joined.matches()) {
                options.add(joined.group(1));
                options.add(joined.group(2));
            } else {
                options.add(option);
            }
        }
        Map<String, String> metadata = fields(options);
        Integer luck = metadata.containsKey("luck") ? Integer.valueOf(metadata.remove("luck")) : null;
        BigDecimal chance = metadata.containsKey("chance") ? new BigDecimal(metadata.remove("chance")) : null;
        if (metadata.containsKey("amount") && !action.startsWith("group")) {
            String amount = metadata.remove("amount");
            if (chance == null && amount.matches("(?:0|1)\\.\\d+") && split(action, ',').stream().anyMatch(field -> field.stripLeading().startsWith("amount="))) {
                chance = new BigDecimal(amount);
            } else action += ",amount=" + amount;
        }
        if (!metadata.isEmpty()) throw new IllegalArgumentException("Unknown drop option: " + metadata.keySet().iterator().next());
        return new Drop(file + ":" + line, line, lastLine, luck, chance, parseAction(action, 0));
    }

    private static Action parseAction(String source, int depth) {
        return parseAction(source, depth, Map.of());
    }

    private static Action parseAction(String source, int depth, Map<String, String> defaults) {
        if (depth > 48) throw new IllegalArgumentException("Drop groups exceed 48 levels of nesting");
        List<String> sequence = split(source, ';');
        if (sequence.size() > 1) {
            return new Action("group", Map.of(), sequence.stream().map(String::strip).filter(child -> !child.isEmpty())
                    .map(child -> parseAction(child, depth + 1, defaults)).toList());
        }
        var group = GROUP_PREFIX.matcher(source);
        if (group.lookingAt()) {
            List<String> fields = split(source, ',');
            String body = fields.getFirst().strip();
            if (!body.endsWith(")")) throw new IllegalArgumentException("Invalid legacy group body");
            var childDefaults = new LinkedHashMap<>(defaults);
            childDefaults.putAll(fields(fields.subList(1, fields.size())));
            var properties = new LinkedHashMap<String, String>();
            if (group.group(1) != null) properties.put("modifier", group.group(1));
            if (childDefaults.containsKey("delay")) properties.put("delay", childDefaults.remove("delay"));
            List<Action> children = split(body.substring(group.end(), body.length() - 1), ';').stream()
                    .map(String::strip)
                    .filter(child -> !child.isEmpty())
                    .map(child -> parseAction(child, depth + 1, childDefaults))
                    .toList();
            return new Action("group", Collections.unmodifiableMap(properties), children);
        }
        Map<String, String> fields = new LinkedHashMap<>(defaults);
        fields.putAll(fields(split(source, ',')));
        String type = fields.getOrDefault("type", "item").toLowerCase(java.util.Locale.ROOT);
        fields.remove("type");
        if (fields.containsKey("id") && !fields.containsKey("ID")) fields.put("ID", fields.remove("id"));
        if (fields.containsKey("Damage") && !fields.containsKey("damage")) fields.put("damage", fields.remove("Damage"));
        if (type.isBlank()) throw new IllegalArgumentException("Empty action type");
        if (type.equals("item") && fields.getOrDefault("ID", "").isBlank()) {
            throw new IllegalArgumentException("Expected an item ID");
        }
        return new Action(type, Collections.unmodifiableMap(fields), List.of());
    }

    private static String repairQuotes(String input) {
        String repaired = ESCAPED_COMMAND_WRAPPER.matcher(input).replaceAll(match ->
                Matcher.quoteReplacement(match.group(1) + "\"" + match.group(2) + "\""));
        repaired = OPEN_ITEM_ID.matcher(repaired).replaceAll(match -> Matcher.quoteReplacement("\"" + match.group(1) + "\""));
        return WISH_MESSAGE.matcher(repaired).replaceAll(match -> Matcher.quoteReplacement(match.group(1) + "\\\"" + match.group(2) + "\\\""));
    }

    private static String repairDelimiters(String input) {
        var result = new StringBuilder(input.length());
        var expected = new ArrayDeque<Character>();
        boolean quoted = false;
        int repairs = 0;
        for (int i = 0; i < input.length(); i++) {
            char value = input.charAt(i);
            if (quoted && value == '\\' && i + 1 < input.length()) {
                result.append(value).append(input.charAt(++i));
                continue;
            }
            if (value == '"') quoted = !quoted;
            if (!quoted) {
                switch (value) {
                    case '(' -> expected.push(')');
                    case '[' -> expected.push(']');
                    case '{' -> expected.push('}');
                    case ')', ']', '}' -> {
                        if (expected.isEmpty()) {
                            if (++repairs > 3) return input;
                            continue;
                        }
                        if (expected.peek() != value) return input;
                        expected.pop();
                    }
                    case '@' -> {
                        if (input.startsWith("@chance=", i) || input.startsWith("@luck=", i)) {
                            if (repairs + expected.size() > 3) return input;
                            while (!expected.isEmpty()) {
                                result.append(expected.pop());
                                repairs++;
                            }
                        }
                    }
                    default -> {}
                }
            }
            result.append(value);
        }
        if (quoted || !expected.isEmpty()) return input;
        return result.toString();
    }

    static Map<String, String> fields(List<String> tokens) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (String token : tokens) {
            if (token.isBlank()) continue;
            int equals = token.indexOf('=');
            if (equals < 0) throw new IllegalArgumentException("Expected a key=value field");
            String key = token.substring(0, equals).strip();
            if (!FIELD_NAME.matcher(key).matches()) throw new IllegalArgumentException("Invalid field name: " + key);
            String value = unquote(token.substring(equals + 1).strip());
            String previous = fields.putIfAbsent(key, value);
            if (previous != null && !previous.equals(value)) throw new IllegalArgumentException("Duplicate field: " + key);
        }
        return fields;
    }

    static String unquote(String value) {
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return QUOTED_ESCAPE.matcher(value.substring(1, value.length() - 1)).replaceAll("$1");
        }
        return value;
    }

    static List<String> split(String source, char separator) {
        List<String> parts = new ArrayList<>();
        ArrayDeque<Character> closers = new ArrayDeque<>();
        boolean quoted = false;
        int start = 0;
        for (int index = 0; index < source.length(); index++) {
            char character = source.charAt(index);
            if (quoted && character == '\\') {
                index++;
            } else if (character == '"') {
                quoted = !quoted;
            } else if (!quoted) {
                switch (character) {
                    case '(' -> closers.push(')');
                    case '[' -> closers.push(']');
                    case '{' -> closers.push('}');
                    case ')', ']', '}' -> {
                        if (closers.isEmpty() || closers.pop() != character) {
                            throw new IllegalArgumentException("Unexpected closing delimiter: " + character);
                        }
                    }
                    default -> {
                        if (character == separator && closers.isEmpty()) {
                            parts.add(source.substring(start, index));
                            start = index + 1;
                        }
                    }
                }
            }
        }
        if (quoted || !closers.isEmpty()) throw new IllegalArgumentException("Unclosed quote or delimiter");
        parts.add(source.substring(start));
        return parts;
    }
}
