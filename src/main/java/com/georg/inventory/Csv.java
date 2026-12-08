package com.georg.inventory;

import java.util.ArrayList;
import java.util.List;

public class Csv {
    public static List<List<String>> read(String text) {
        if (text.startsWith("\ufeff")) text = text.substring(1);
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        boolean closed = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                        closed = true;
                    }
                } else field.append(c);
            } else if (c == ',' || c == '\n' || c == '\r') {
                row.add(field.toString());
                field.setLength(0);
                closed = false;
                if (c != ',') {
                    if (!(row.size() == 1 && row.getFirst().isBlank())) rows.add(row);
                    row = new ArrayList<>();
                    if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                }
            } else if (c == '"' && field.isEmpty() && !closed) {
                quoted = true;
            } else {
                if (closed || c == '"') throw new IllegalArgumentException("Invalid CSV quotes.");
                field.append(c);
            }
        }
        if (quoted) throw new IllegalArgumentException("Unclosed CSV quote.");
        if (!row.isEmpty() || !field.isEmpty() || closed) {
            row.add(field.toString());
            rows.add(row);
        }
        return rows;
    }

    public static String cell(String value) {
        if (value == null) value = "";
        String stripped = value.stripLeading();
        if (!stripped.isEmpty() && "=+-@".indexOf(stripped.charAt(0)) >= 0) value = "'" + value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
