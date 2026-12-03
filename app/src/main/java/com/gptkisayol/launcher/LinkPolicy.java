package com.gptkisayol.launcher;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class LinkPolicy {
    private static final Pattern LINK = Pattern.compile("https://[^\\s<>\\\"']+", Pattern.CASE_INSENSITIVE);
    static String validate(String input) {
        try {
            URI uri = new URI(input.trim());
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null ||
                !(host.equalsIgnoreCase("chatgpt.com") || host.equalsIgnoreCase("chat.openai.com")) ||
                uri.getRawUserInfo() != null || uri.getPort() != -1) return null;
            return uri.toASCIIString();
        } catch (Exception ex) { return null; }
    }
    static String extract(String text) {
        if (text == null) return null;
        String direct = validate(text);
        if (direct != null) return direct;
        Matcher m = LINK.matcher(text);
        while (m.find()) {
            String url = validate(m.group().replaceAll("[.,;!?)\\]}]+$", ""));
            if (url != null) return url;
        }
        return null;
    }
    static String kind(String url) {
        String path = URI.create(url).getPath().toLowerCase(Locale.ROOT);
        if (path.startsWith("/share/")) return "chat";
        if (path.contains("/c/") || path.startsWith("/c/")) return "chat";
        if (path.startsWith("/g/")) return "project";
        return "chat";
    }
    static String normalizeFolder(String raw) {
        StringBuilder out = new StringBuilder();
        for (String segment : raw.split("/")) {
            String s = segment.trim();
            if (s.isEmpty()) continue;
            if (out.length() > 0) out.append('/');
            out.append(s);
        }
        return out.toString();
    }
}
