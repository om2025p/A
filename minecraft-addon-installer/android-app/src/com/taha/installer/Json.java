package com.taha.installer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal JSON reader: enough for pack manifests and small enough to unit test off-device. */
final class Json {
    private final String text;
    private int pos;

    private Json(String text) {
        this.text = text;
    }

    static Object parse(String text) {
        Json json = new Json(text);
        json.skip();
        Object value = json.readValue();
        json.skip();
        if (json.pos != text.length()) {
            throw new IllegalArgumentException("JSON has trailing data at offset " + json.pos);
        }
        return value;
    }

    static Map<String, Object> asObject(Object value) {
        if (value instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) value;
            return map;
        }
        return new LinkedHashMap<String, Object>();
    }

    static List<Object> asList(Object value) {
        if (value instanceof List) {
            @SuppressWarnings("unchecked")
            List<Object> list = (List<Object>) value;
            return list;
        }
        return new ArrayList<Object>();
    }

    static String str(Map<String, Object> map, String key, String fallback) {
        Object value = map.get(key);
        return value instanceof String ? (String) value : fallback;
    }

    static String version(Map<String, Object> map, String key) {
        List<Object> parts = asList(map.get(key));
        if (parts.isEmpty()) {
            Object raw = map.get(key);
            return raw instanceof String ? (String) raw : "?";
        }
        StringBuilder out = new StringBuilder();
        for (Object part : parts) {
            if (out.length() > 0) {
                out.append('.');
            }
            out.append(part instanceof Number ? String.valueOf(((Number) part).intValue()) : String.valueOf(part));
        }
        return out.toString();
    }

    private Object readValue() {
        char c = peek();
        if (c == '{') {
            return readObject();
        }
        if (c == '[') {
            return readArray();
        }
        if (c == '"') {
            return readString();
        }
        if (c == 't') {
            expect("true");
            return Boolean.TRUE;
        }
        if (c == 'f') {
            expect("false");
            return Boolean.FALSE;
        }
        if (c == 'n') {
            expect("null");
            return null;
        }
        return readNumber();
    }

    private Map<String, Object> readObject() {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        pos++;
        skip();
        if (peek() == '}') {
            pos++;
            return map;
        }
        while (true) {
            skip();
            String key = readString();
            skip();
            if (peek() != ':') {
                throw new IllegalArgumentException("expected ':' at " + pos);
            }
            pos++;
            skip();
            map.put(key, readValue());
            skip();
            char c = peek();
            pos++;
            if (c == '}') {
                return map;
            }
            if (c != ',') {
                throw new IllegalArgumentException("expected ',' or '}' at " + (pos - 1));
            }
        }
    }

    private List<Object> readArray() {
        List<Object> list = new ArrayList<Object>();
        pos++;
        skip();
        if (peek() == ']') {
            pos++;
            return list;
        }
        while (true) {
            skip();
            list.add(readValue());
            skip();
            char c = peek();
            pos++;
            if (c == ']') {
                return list;
            }
            if (c != ',') {
                throw new IllegalArgumentException("expected ',' or ']' at " + (pos - 1));
            }
        }
    }

    private String readString() {
        if (peek() != '"') {
            throw new IllegalArgumentException("expected string at " + pos);
        }
        pos++;
        StringBuilder out = new StringBuilder();
        while (true) {
            char c = text.charAt(pos++);
            if (c == '"') {
                return out.toString();
            }
            if (c != '\\') {
                out.append(c);
                continue;
            }
            char escape = text.charAt(pos++);
            if (escape == 'n') {
                out.append('\n');
            } else if (escape == 't') {
                out.append('\t');
            } else if (escape == 'r') {
                out.append('\r');
            } else if (escape == 'b') {
                out.append('\b');
            } else if (escape == 'f') {
                out.append('\f');
            } else if (escape == 'u') {
                out.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
                pos += 4;
            } else {
                out.append(escape);
            }
        }
    }

    private Double readNumber() {
        int start = pos;
        while (pos < text.length() && "+-.eE0123456789".indexOf(text.charAt(pos)) >= 0) {
            pos++;
        }
        if (start == pos) {
            throw new IllegalArgumentException("invalid value at " + start);
        }
        return Double.valueOf(text.substring(start, pos));
    }

    private void expect(String literal) {
        if (!text.startsWith(literal, pos)) {
            throw new IllegalArgumentException("expected " + literal + " at " + pos);
        }
        pos += literal.length();
    }

    private char peek() {
        if (pos >= text.length()) {
            throw new IllegalArgumentException("unexpected end of JSON");
        }
        return text.charAt(pos);
    }

    private void skip() {
        while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
            pos++;
        }
    }
}
