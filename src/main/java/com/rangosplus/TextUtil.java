package com.rangosplus;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextUtil {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();

    private static final Pattern DURATION_PART = Pattern.compile("(\\d+)([smhdw])", Pattern.CASE_INSENSITIVE);

    private TextUtil() {}

    /** Convierte texto con &a, &l, &#RRGGBB... en un Component. */
    public static Component color(String text) {
        return LEGACY.deserialize(text == null ? "" : text);
    }

    /** Busca el primer color definido en un Component. */
    public static TextColor findColor(Component c) {
        if (c.color() != null) return c.color();
        for (Component child : c.children()) {
            TextColor found = findColor(child);
            if (found != null) return found;
        }
        return null;
    }

    /** Color de un codigo tipo "&6" o "&#ff8800"; null si no define color. */
    public static TextColor colorOf(String code) {
        if (code == null || code.isEmpty()) return null;
        return findColor(color(code + "x"));
    }

    /**
     * Normaliza la entrada del usuario a un codigo guardable:
     * "&6", "6", "&#ff8800", "#ff8800", "gold"... Devuelve null si no es valido.
     */
    public static String normalizeColor(String input) {
        if (input == null) return null;
        String in = input.trim();
        if (in.isEmpty()) return null;

        // Nombres: red, gold, dark_aqua...
        NamedTextColor named = NamedTextColor.NAMES.value(in.toLowerCase().replace(' ', '_'));
        if (named != null) return "&" + named.asHexString();

        // Hex sin ampersand
        if (in.matches("(?i)#[0-9a-f]{6}")) return "&" + in.toLowerCase();
        // Un solo caracter de color: "a", "6"
        if (in.matches("(?i)[0-9a-f]")) in = "&" + in;

        // Codigo(s) con ampersand, que deben dar un color valido
        if (in.startsWith("&") && colorOf(in) != null) return in;
        return null;
    }

    /** Convierte "1d12h30m" a milisegundos; -1 si es invalido. */
    public static long parseDuration(String text) {
        if (text == null || text.isEmpty()) return -1;
        Matcher m = DURATION_PART.matcher(text);
        long total = 0;
        int end = 0;
        while (m.find()) {
            if (m.start() != end) return -1;
            end = m.end();
            long n = Long.parseLong(m.group(1));
            switch (Character.toLowerCase(m.group(2).charAt(0))) {
                case 's' -> total += n * 1000L;
                case 'm' -> total += n * 60_000L;
                case 'h' -> total += n * 3_600_000L;
                case 'd' -> total += n * 86_400_000L;
                case 'w' -> total += n * 604_800_000L;
                default -> { return -1; }
            }
        }
        if (end != text.length() || total <= 0) return -1;
        return total;
    }

    public static String formatDuration(long millis) {
        long s = Math.max(0, millis / 1000);
        long d = s / 86400; s %= 86400;
        long h = s / 3600; s %= 3600;
        long m = s / 60; s %= 60;
        StringBuilder sb = new StringBuilder();
        if (d > 0) sb.append(d).append("d ");
        if (h > 0) sb.append(h).append("h ");
        if (m > 0) sb.append(m).append("m ");
        if (s > 0 || sb.length() == 0) sb.append(s).append("s");
        return sb.toString().trim();
    }
}
