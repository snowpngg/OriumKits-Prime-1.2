package dev.oivoid.oriumskits;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Util {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final Pattern FULL = Pattern.compile("^(\\d+[dhms])+$");
    private static final Pattern PART = Pattern.compile("(\\d+)([dhms])");

    private Util() {}

    public static Component mm(String s) {
        return MM.deserialize(s).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /** Retorna segundos, ou -1 se inválido. */
    public static long parseTime(String in) {
        in = in.toLowerCase();
        if (in.matches("\\d+")) return Long.parseLong(in);
        if (!FULL.matcher(in).matches()) return -1;
        Matcher m = PART.matcher(in);
        long t = 0;
        while (m.find()) {
            long v = Long.parseLong(m.group(1));
            switch (m.group(2).charAt(0)) {
                case 'd' -> t += v * 86400;
                case 'h' -> t += v * 3600;
                case 'm' -> t += v * 60;
                default -> t += v;
            }
        }
        return t;
    }

    public static String format(long s) {
        if (s <= 0) return "0s";
        long d = s / 86400, h = s % 86400 / 3600, m = s % 3600 / 60, x = s % 60;
        StringBuilder sb = new StringBuilder();
        if (d > 0) sb.append(d).append("d ");
        if (h > 0) sb.append(h).append("h ");
        if (m > 0) sb.append(m).append("m ");
        if (x > 0) sb.append(x).append("s");
        return sb.toString().trim();
    }
}
