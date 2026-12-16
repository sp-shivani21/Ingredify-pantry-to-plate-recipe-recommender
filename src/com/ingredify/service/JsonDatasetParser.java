package com.ingredify.service;

import com.ingredify.model.Recipe;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lightweight recursive-descent JSON parser for cleaned_recipes.json.
 * Also normalizes BOM characters and sanitizes diet labels.
 */
public class JsonDatasetParser {
    private static final Set<String> NON_VEG_KEYWORDS = Set.of(
        "chicken", "mutton", "fish", "prawn", "prawns", "shrimp", "shrimps",
        "lamb", "beef", "pork", "crab", "crabs", "salmon", "pomfret", "surmai",
        "rawas", "rohu", "katla", "hilsa", "lobster", "squid", "keema", "murg",
        "murgh", "gosht", "duck", "turkey"
    );

    private final String json;
    private int pos = 0;

    private JsonDatasetParser(String json) {
        this.json = json;
    }

    public static List<Recipe> parseRecipesFile(Path filePath) throws IOException {
        String content = Files.readString(filePath, StandardCharsets.UTF_8);
        if (content.startsWith("\uFEFF")) {
            content = content.substring(1);
        }

        JsonDatasetParser parser = new JsonDatasetParser(content);
        Object root = parser.parseValue();
        if (!(root instanceof List<?> list)) {
            throw new IOException("Expected top-level JSON array in " + filePath);
        }

        List<Recipe> recipes = new ArrayList<>(list.size());
        for (Object item : list) {
            if (item instanceof Map<?, ?> map) {
                recipes.add(mapToRecipe(map));
            }
        }
        return recipes;
    }

    private static Recipe mapToRecipe(Map<?, ?> map) {
        Recipe recipe = new Recipe();
        recipe.setName(asString(map.get("name"), "Untitled Recipe"));
        recipe.setCuisine(asString(map.get("cuisine"), "Indian"));
        recipe.setCourse(asString(map.get("course"), "Main Course"));
        recipe.setDescription(asString(map.get("description"), ""));

        Object prepObj = map.get("prepTimeMinutes");
        if (prepObj instanceof Number num) {
            recipe.setPrepTimeMinutes(num.intValue());
        }

        recipe.setIngredients(asStringList(map.get("ingredients")));
        recipe.setSteps(asStringList(map.get("steps")));
        recipe.setDiet(sanitizeDiet(asString(map.get("diet"), "Vegetarian"), recipe));
        return recipe;
    }

    private static String sanitizeDiet(String rawDiet, Recipe recipe) {
        String diet = rawDiet.replace("Vegeterian", "Vegetarian").trim();
        if (diet.isEmpty()) {
            diet = "Vegetarian";
        }

        StringBuilder sb = new StringBuilder(recipe.getName().toLowerCase());
        for (String ing : recipe.getIngredients()) {
            sb.append(' ').append(ing.toLowerCase());
        }
        String text = sb.toString()
            .replace("eggplant", "")
            .replace("eggless", "")
            .replace("soya keema", "")
            .replace("veg keema", "")
            .replace("turkey berry", "")
            .replace("turkey berries", "");

        for (String token : text.split("[^a-z]+")) {
            if (NON_VEG_KEYWORDS.contains(token)) {
                if (!diet.toLowerCase().contains("non")) {
                    return diet.toLowerCase().contains("protein")
                        ? "High Protein Non-Vegetarian"
                        : "Non-Vegetarian";
                }
                break;
            }
        }
        return diet.replace("Non Vegetarian", "Non-Vegetarian");
    }

    private static String asString(Object val, String fallback) {
        if (val == null) return fallback;
        String s = val.toString()
            .replace("\uFEFF", "")
            .replace('\u00A0', ' ')
            .trim();
        return (s.isEmpty() || s.equalsIgnoreCase("nan")) ? fallback : s;
    }

    private static List<String> asStringList(Object val) {
        List<String> result = new ArrayList<>();
        if (val instanceof List<?> list) {
            for (Object item : list) {
                if (item != null) {
                    String s = asString(item, "");
                    if (!s.isEmpty()) result.add(s);
                }
            }
        }
        return result;
    }

    // ---- Recursive Descent Parser ----

    private Object parseValue() {
        skipWhitespace();
        if (pos >= json.length()) return null;

        char ch = json.charAt(pos);
        return switch (ch) {
            case '{' -> parseObject();
            case '[' -> parseArray();
            case '"' -> parseString();
            case 't', 'f' -> parseBoolean();
            case 'n' -> parseNull();
            default -> parseNumber();
        };
    }

    private Map<String, Object> parseObject() {
        Map<String, Object> map = new LinkedHashMap<>();
        pos++; // skip '{'
        skipWhitespace();
        if (peek() == '}') {
            pos++;
            return map;
        }
        while (pos < json.length()) {
            skipWhitespace();
            String key = parseString();
            skipWhitespace();
            if (peek() == ':') pos++;
            Object value = parseValue();
            map.put(key, value);
            skipWhitespace();
            char next = peek();
            if (next == ',') {
                pos++;
            } else if (next == '}') {
                pos++;
                break;
            } else {
                break;
            }
        }
        return map;
    }

    private List<Object> parseArray() {
        List<Object> list = new ArrayList<>();
        pos++; // skip '['
        skipWhitespace();
        if (peek() == ']') {
            pos++;
            return list;
        }
        while (pos < json.length()) {
            list.add(parseValue());
            skipWhitespace();
            char next = peek();
            if (next == ',') {
                pos++;
            } else if (next == ']') {
                pos++;
                break;
            } else {
                break;
            }
        }
        return list;
    }

    private String parseString() {
        pos++; // skip opening '"'
        StringBuilder sb = new StringBuilder();
        while (pos < json.length()) {
            char ch = json.charAt(pos++);
            if (ch == '"') {
                return sb.toString();
            }
            if (ch == '\\' && pos < json.length()) {
                char esc = json.charAt(pos++);
                switch (esc) {
                    case '"', '\\', '/' -> sb.append(esc);
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'u' -> {
                        if (pos + 4 <= json.length()) {
                            String hex = json.substring(pos, pos + 4);
                            sb.append((char) Integer.parseInt(hex, 16));
                            pos += 4;
                        }
                    }
                    default -> sb.append(esc);
                }
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    private Number parseNumber() {
        int start = pos;
        if (peek() == '-') pos++;
        while (pos < json.length()) {
            char c = json.charAt(pos);
            if ((c >= '0' && c <= '9') || c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
                pos++;
            } else {
                break;
            }
        }
        String raw = json.substring(start, pos);
        if (raw.contains(".") || raw.contains("e") || raw.contains("E")) {
            return Double.parseDouble(raw);
        }
        return Long.parseLong(raw);
    }

    private Boolean parseBoolean() {
        if (json.startsWith("true", pos)) {
            pos += 4;
            return Boolean.TRUE;
        }
        pos += 5;
        return Boolean.FALSE;
    }

    private Object parseNull() {
        pos += 4;
        return null;
    }

    private void skipWhitespace() {
        while (pos < json.length() && Character.isWhitespace(json.charAt(pos))) {
            pos++;
        }
    }

    private char peek() {
        return pos < json.length() ? json.charAt(pos) : '\0';
    }
}
