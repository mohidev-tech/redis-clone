package com.redisclone.server;

import java.util.ArrayList;
import java.util.List;

/**
 * Minimal RESP2 codec — enough to talk to redis-cli for the GET/SET/DEL/INCR
 * subset this server implements. RESP3 / pub-sub / streams are out of scope.
 */
public class ProtocolParser {

    public static List<String> parse(String input) {
        List<String> result = new ArrayList<>();
        if (input == null || input.isEmpty()) return result;

        String[] lines = input.split("\r\n");
        if (lines.length == 0) return result;

        String first = lines[0];
        if (first.startsWith("*")) {
            int n = Integer.parseInt(first.substring(1));
            int i = 1;
            for (int k = 0; k < n && i < lines.length; k++) {
                String header = lines[i];
                if (header.startsWith("$")) {
                    i++;
                    if (i < lines.length) {
                        result.add(lines[i]);
                        i++;
                    }
                } else if (header.startsWith(":")) {
                    result.add(header.substring(1));
                    i++;
                } else {
                    i++;
                }
            }
        } else if (first.startsWith("$") && lines.length > 1) {
            result.add(lines[1]);
        } else if (first.startsWith("+")) {
            result.add(first.substring(1));
        } else {
            // Inline command fallback: "PING\r\n" or "GET foo"
            for (String tok : first.split(" ")) {
                if (!tok.isBlank()) result.add(tok);
            }
        }
        return result;
    }

    public static String encodeSimpleString(String s) { return "+" + s + "\r\n"; }
    public static String encodeError(String e)        { return "-" + e + "\r\n"; }
    public static String encodeInteger(long v)        { return ":" + v + "\r\n"; }

    public static String encodeBulkString(String s) {
        if (s == null) return "$-1\r\n";
        return "$" + s.length() + "\r\n" + s + "\r\n";
    }

    public static String encodeArray(List<String> items) {
        StringBuilder sb = new StringBuilder();
        sb.append("*").append(items.size()).append("\r\n");
        for (String it : items) sb.append(encodeBulkString(it));
        return sb.toString();
    }
}
