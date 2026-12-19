package me.aurelia.cf;

import java.util.Map;

/** Metni "small caps" (kucuk buyuk harf) gorunumune cevirir. MiniMessage etiketlerini (<...>) ve {yer tutucu} alanlarini atlar. */
public final class SmallCaps {
    private static final Map<Character, Character> MAP = Map.ofEntries(
            Map.entry('a', 'ᴀ'), Map.entry('b', 'ʙ'), Map.entry('c', 'ᴄ'), Map.entry('d', 'ᴅ'),
            Map.entry('e', 'ᴇ'), Map.entry('f', 'ꜰ'), Map.entry('g', 'ɢ'), Map.entry('h', 'ʜ'),
            Map.entry('i', 'ɪ'), Map.entry('ı', 'ɪ'), Map.entry('j', 'ᴊ'), Map.entry('k', 'ᴋ'),
            Map.entry('l', 'ʟ'), Map.entry('m', 'ᴍ'), Map.entry('n', 'ɴ'), Map.entry('o', 'ᴏ'),
            Map.entry('p', 'ᴘ'), Map.entry('q', 'ǫ'), Map.entry('r', 'ʀ'), Map.entry('s', 'ꜱ'),
            Map.entry('t', 'ᴛ'), Map.entry('u', 'ᴜ'), Map.entry('v', 'ᴠ'), Map.entry('w', 'ᴡ'),
            Map.entry('y', 'ʏ'), Map.entry('z', 'ᴢ'));

    private SmallCaps() {}

    public static String convert(String s) {
        StringBuilder sb = new StringBuilder();
        int depth = 0; // <...> ve {...} icindeyken cevirme
        for (char ch : s.toCharArray()) {
            if (ch == '<' || ch == '{') depth++;
            if (depth > 0) {
                sb.append(ch);
                if (ch == '>' || ch == '}') depth--;
                continue;
            }
            char lower = ch == 'İ' ? 'i' : Character.toLowerCase(ch);
            Character m = MAP.get(lower);
            sb.append(m != null ? m : (Character.isLetter(ch) ? lower : ch));
        }
        return sb.toString();
    }
}
