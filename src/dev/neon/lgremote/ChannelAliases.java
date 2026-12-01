package dev.neon.lgremote;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Shared channel-name normalization and Romanian/European cable alias resolution. */
public final class ChannelAliases {
    private static final Map<String, String[]> ALIASES = new HashMap<>();

    static {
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
        ALIASES.put("antena3cnn", new String[]{"antena3"});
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
    }

    private ChannelAliases() {}

    public static String stripSuffix(String name) {
        if (name == null) return "";
        String cur = name.trim();
        for (int i = 0; i < 4; i++) {
            String next = cur.replaceAll("(?i)[\\s._-]+(HD|UHD|4K|FHD|SD|RO|HU|TV|EUROPE)$", "").trim();
            if (next.equals(cur) || next.isEmpty()) break;
            cur = next;
        }
        return cur;
    }

    public static String normalize(String s) {
        if (s == null) return "";
        String norm = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return norm.toLowerCase(Locale.US).replaceAll("[^a-z0-9]", "");
    }

    public static List<String> candidateKeys(String channelName) {
        Set<String> out = new LinkedHashSet<>();
        String exact = normalize(channelName);
        String stripped = normalize(stripSuffix(channelName));

        addWithAliases(out, exact);
        addWithAliases(out, stripped);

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
