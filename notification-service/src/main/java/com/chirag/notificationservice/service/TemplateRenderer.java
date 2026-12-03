package com.chirag.notificationservice.service;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Replaces each {{name}} in a template with its value. A name with no value becomes empty text,
// so a missing detail never shows as "{{pharmacyPhone}}" in a patient's message.
public final class TemplateRenderer {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*(\\w+)\\s*}}");

    private TemplateRenderer() {
    }

    public static String render(String template, Map<String, String> values) {
        if (template == null) {
            return "";
        }
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String value = values.get(matcher.group(1));
            matcher.appendReplacement(out, Matcher.quoteReplacement(value == null ? "" : value));
        }
        matcher.appendTail(out);
        return out.toString();
    }
}
