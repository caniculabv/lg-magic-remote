package dev.neon.lgremote;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Shared channel-name normalization and international cable alias resolution. */
public final class ChannelAliases {
    private static final Map<String, String[]> ALIASES = new HashMap<>();

    static {
        // Romanian & Hungarian cable aliases (preserved)
        ALIASES.put("bbcworldnews", new String[]{"bbcnews", "bbcworld"});
        ALIASES.put("bbcnews", new String[]{"bbcworldnews", "bbcnews"});
        ALIASES.put("historychannel", new String[]{"history", "history2"});
        ALIASES.put("fishingandhunting", new String[]{"thefishinghuntingchannel", "fishinghunting"});
        ALIASES.put("thefishinghuntingchannel", new String[]{"fishingandhunting", "fishinghunting"});
        ALIASES.put("balcanmusictv", new String[]{"balcanmusic"});
        ALIASES.put("rtt", new String[]{"rttbrasov"});
        ALIASES.put("natgeowild", new String[]{"nationalgeographicwild", "natgeowild"});
        ALIASES.put("nationalgeographicwild", new String[]{"natgeowild"});
        ALIASES.put("natgeo", new String[]{"nationalgeographic", "natgeopeople"});
        ALIASES.put("nationalgeographic", new String[]{"natgeo"});
        ALIASES.put("hitmusic", new String[]{"htmusicchannel", "hitmusicchannel"});
        ALIASES.put("magyarslagertv", new String[]{"slagertv", "magyarslager"});
        ALIASES.put("slagertv", new String[]{"magyarslagertv"});
        ALIASES.put("magyaratv", new String[]{"atv"});
        ALIASES.put("atv", new String[]{"magyaratv"});
        ALIASES.put("tvrtgmures", new String[]{"tvrtargumures"});
        ALIASES.put("tvrtargumures", new String[]{"tvrtgmures"});
        ALIASES.put("euronewsro", new String[]{"euronewsromania", "euronews"});
        ALIASES.put("euronewsrohd", new String[]{"euronewsromania", "euronewsro"});
        ALIASES.put("euronewsromania", new String[]{"euronewsro", "euronews"});
        ALIASES.put("euronews", new String[]{"euronewsromania", "euronewsro"});
        ALIASES.put("antena3", new String[]{"antena3cnn"});
        ALIASES.put("antena3hd", new String[]{"antena3cnn", "antena3"});
        ALIASES.put("antena3cnn", new String[]{"antena3"});
        ALIASES.put("antena3cnnhd", new String[]{"antena3cnn", "antena3"});
        ALIASES.put("cnn", new String[]{"cnninternational", "antena3cnn"});
        ALIASES.put("eraly", new String[]{"erdelytv"});
        ALIASES.put("erdelytv", new String[]{"erdelytv"});
        ALIASES.put("tralaladeseneanimate", new String[]{"tralaladeseneanimate", "tralala"});
        ALIASES.put("primahistory", new String[]{"primahistory"});
        ALIASES.put("tv2", new String[]{"tv2"});
        ALIASES.put("hbo", new String[]{"hbo", "hbo1"});
        ALIASES.put("digi4k", new String[]{"digi4k", "digi"});
        ALIASES.put("eurosport", new String[]{"eurosport1", "eurosport"});
        ALIASES.put("eurosport1", new String[]{"eurosport", "eurosport1"});
        ALIASES.put("m1europe", new String[]{"m1"});
        ALIASES.put("m2europe", new String[]{"m2"});
        ALIASES.put("m4sporteurope", new String[]{"m4sport"});
        ALIASES.put("dunaeurope", new String[]{"duna"});

        // International broadcast aliases
        ALIASES.put("daserste", new String[]{"ard", "daserste"});
        ALIASES.put("ard", new String[]{"daserste", "ard"});
        ALIASES.put("prosieben", new String[]{"pro7", "prosieben"});
        ALIASES.put("pro7", new String[]{"prosieben", "pro7"});
        ALIASES.put("rtltelevision", new String[]{"rtl", "rtltelevision"});
        ALIASES.put("rtl", new String[]{"rtltelevision", "rtl"});
        ALIASES.put("bbcone", new String[]{"bbc1", "bbcone"});
        ALIASES.put("bbc1", new String[]{"bbcone", "bbc1"});
        ALIASES.put("bbctwo", new String[]{"bbc2", "bbctwo"});
        ALIASES.put("bbc2", new String[]{"bbctwo", "bbc2"});
        ALIASES.put("itv1", new String[]{"itv", "itv1"});
        ALIASES.put("itv", new String[]{"itv1", "itv"});
        ALIASES.put("channel4", new String[]{"ch4", "c4", "channel4"});
        ALIASES.put("ch4", new String[]{"channel4", "ch4"});
        ALIASES.put("la1", new String[]{"tve1", "la1"});
        ALIASES.put("tve1", new String[]{"la1", "tve1"});
        ALIASES.put("rai1", new String[]{"raiuno", "rai1"});
        ALIASES.put("raiuno", new String[]{"rai1", "raiuno"});
        ALIASES.put("france2", new String[]{"f2", "france2"});
        ALIASES.put("f2", new String[]{"france2", "f2"});
        ALIASES.put("npo1", new String[]{"nederland1", "npo1"});
        ALIASES.put("nederland1", new String[]{"npo1", "nederland1"});
        ALIASES.put("svt1", new String[]{"svt1"});
        ALIASES.put("tvp1", new String[]{"tvp1"});
        ALIASES.put("orf1", new String[]{"orfeins", "orf1"});
        ALIASES.put("orfeins", new String[]{"orf1", "orfeins"});
    }

    private ChannelAliases() {}

    public static String stripSuffix(String name) {
        if (name == null) return "";
        String cur = name.trim();
        for (int i = 0; i < 4; i++) {
            String next = cur
                    .replaceAll("(?i)\\s*\\((?:RO|HU|DE|AT|CH|UK|GB|IE|FR|ES|IT|NL|BE|PT|PL|CZ|SK|BG|GR|HR|RS|SI|UA|SE|NO|DK|FI|TR|LT|LV|EE|US|CA|MX|BR|AR|AU|NZ|IN|JP|KR|ZA|HD|UHD|FHD|SD|HEVC)\\)\\s*$", "")
                    .replaceAll("(?i)[\\s._-]+(HD|UHD|4K|FHD|SD|HEVC|RO|HU|DE|UK|FR|ES|IT|PL|TV|EUROPE)$", "")
                    .trim();
            if (next.equals(cur) || next.isEmpty()) break;
            cur = next;
        }
        return cur;
    }

    public static String normalize(String s) {
        if (s == null) return "";
        String norm = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        // Preserve '+' timeshift marker (e.g. "+1") distinct from main channel
        return norm.toLowerCase(Locale.US)
                .replaceAll("\\+(\\d+)", "plus$1")
                .replaceAll("[^a-z0-9]", "");
    }

    public static List<String> candidateKeys(String channelName) {
        Set<String> out = new LinkedHashSet<>();
        String exact = normalize(channelName);
        String stripped = normalize(stripSuffix(channelName));

        addWithAliases(out, exact);
        addWithAliases(out, stripped);

        if (!exact.isEmpty() && exact.length() > 5) {
            String[] glued = {"uhd", "fhd", "hd", "sd"};
            for (String g : glued) {
                if (exact.endsWith(g) && exact.length() > g.length() + 2) {
                    addWithAliases(out, exact.substring(0, exact.length() - g.length()));
                }
            }
        }

        if (!stripped.isEmpty()) {
            if (stripped.endsWith("channel") && stripped.length() > 8) {
                addWithAliases(out, stripped.substring(0, stripped.length() - 7));
            }
            if (stripped.endsWith("romania") && stripped.length() > 8) {
                addWithAliases(out, stripped.substring(0, stripped.length() - 7));
            }
            if (stripped.equals("eurosport")) {
                out.add("eurosport1");
            }
            out.add(stripped + "ro");
            out.add(stripped + "romania");
            out.add(stripped + "tv");
            out.add(stripped + "hd");
            String noTv = stripped.replace("tv", "");
            if (noTv.length() >= 3) out.add(noTv);
        }
        return new ArrayList<>(out);
    }

    private static void addWithAliases(Set<String> out, String key) {
        if (key == null || key.isEmpty()) return;
        out.add(key);
        String[] mapped = ALIASES.get(key);
        if (mapped != null) {
            for (String m : mapped) {
                if (!m.isEmpty()) out.add(m);
            }
        }
    }
}
