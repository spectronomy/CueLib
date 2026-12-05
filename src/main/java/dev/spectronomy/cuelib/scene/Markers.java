package dev.spectronomy.cuelib.scene;

import dev.spectronomy.cuelib.api.Act;
import dev.spectronomy.cuelib.api.CamPose;
import dev.spectronomy.cuelib.api.CueException;
import dev.spectronomy.cuelib.api.SceneDef;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * markers are named entities (armor stands, usually) inside a scene's structure. the name says what they are:
 * "seat:1", "spot:host", "camera:main fov=50 pitch=10". this file turns those names into a SceneDef and says
 * clearly what's wrong when a name doesn't make sense. no game state in here, so it's easy to test.
 */
public final class Markers {
    public enum Kind { SEAT, SPOT, CAMERA }

    /** params are numbers (fov=50), words are the rest (act=wave, hold=minecraft:cake, skin=Notch) */
    public record Marker(Kind kind, String name, Map<String, Float> params, Map<String, String> words) {}

    /** a marker as it stands in the structure: pos relative to the origin, yaw from its rotation, pitch from its head */
    public record Placed(Marker marker, Vec3 pos, float yaw, float headPitch) {}

    /** a camera marker is a stand-in for a person: the lens sits where a player's eyes would be */
    public static final float EYES = 1.62f;

    private static final Pattern PREFIX = Pattern.compile("(?i)^\\s*(seat|spot|camera)\\s*:(.*)$");
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_.\\-]+");
    private static final Pattern PARAM = Pattern.compile("([a-z]+)=(\\S+)");
    private static final Pattern NUMBER = Pattern.compile("-?\\d+(?:\\.\\d+)?");
    private static final Pattern PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final Map<Kind, Set<String>> KNOWN = Map.of(
            Kind.SEAT, Set.of("pitch", "act", "hold", "skin"), Kind.SPOT, Set.of("pitch", "act", "hold", "skin"), Kind.CAMERA, Set.of("pitch", "roll", "fov"));
    private static final Set<String> WORDS = Set.of("act", "hold", "skin");

    /** null when the name isn't meant as a marker at all; a broken marker adds a problem and gives null too */
    public static @Nullable Marker parse(String raw, List<String> problems) {
        Matcher m = PREFIX.matcher(raw);
        if (!m.matches()) return null;
        Kind kind = Kind.valueOf(m.group(1).toUpperCase(Locale.ROOT));
        String[] words = m.group(2).trim().split("\\s+");
        if (words[0].isEmpty() || !NAME.matcher(words[0]).matches()) {
            problems.add("marker '" + raw + "': the name after ':' can only have letters, digits, _ . and -, like " + kind.name().toLowerCase(Locale.ROOT) + ":1");
            return null;
        }
        Map<String, Float> params = new HashMap<>();
        Map<String, String> named = new HashMap<>();
        for (int i = 1; i < words.length; i++) {
            Matcher p = PARAM.matcher(words[i]);
            if (!p.matches()) {
                problems.add("marker '" + raw + "': don't get '" + words[i] + "', settings look like fov=50");
                return null;
            }
            String key = p.group(1), value = p.group(2);
            if (!KNOWN.get(kind).contains(key)) {
                problems.add("marker '" + raw + "': " + kind.name().toLowerCase(Locale.ROOT) + " has no setting '" + key + "' (it has " + String.join(", ", KNOWN.get(kind).stream().sorted().toList()) + ")");
                return null;
            }
            String wrong = !WORDS.contains(key) ? (NUMBER.matcher(value).matches() ? null : "a number")
                    : switch (key) {
                        case "act" -> Act.kind(value) != null ? null : "wave, lie or none";
                        case "hold" -> ResourceLocation.tryParse(value) != null ? null : "an item id like minecraft:cake";
                        default -> PLAYER_NAME.matcher(value).matches() ? null : "a player name";
                    };
            if (wrong != null) {
                problems.add("marker '" + raw + "': " + key + "=" + value + " should be " + wrong);
                return null;
            }
            if (WORDS.contains(key)) named.put(key, value);
            else params.put(key, Float.parseFloat(value));
        }
        return new Marker(kind, words[0], params, named);
    }

    /** builds the scene, or throws with every problem found, one per line */
    public static SceneDef build(ResourceLocation id, Vec3i size, List<Placed> placed, List<String> problems) throws CueException {
        problems = new ArrayList<>(problems);
        SceneDef.Builder b = SceneDef.builder(id).size(size);
        Map<String, Kind> placeNames = new HashMap<>();
        Map<String, Boolean> cameraNames = new HashMap<>();
        for (Placed p : placed) {
            Marker m = p.marker;
            float pitch = m.params.getOrDefault("pitch", p.headPitch);
            if (m.kind == Kind.CAMERA) {
                if (cameraNames.put(m.name, true) != null) { problems.add("two markers named camera:" + m.name); continue; }
                b.camera(m.name, camera(m, p.pos, p.yaw, p.headPitch));
            } else {
                Kind before = placeNames.put(m.name, m.kind);
                if (before != null) { problems.add("two places named '" + m.name + "' (" + before.name().toLowerCase(Locale.ROOT) + " and " + m.kind.name().toLowerCase(Locale.ROOT) + ")"); continue; }
                Act.Kind act = Act.kind(m.words.getOrDefault("act", "none"));
                String hold = m.words.get("hold");
                b.place(new SceneDef.Place(m.name, p.pos, p.yaw, pitch, m.kind == Kind.SEAT,
                        new Act(act, hold == null ? null : ResourceLocation.tryParse(hold)), m.words.get("skin")));
            }
            if (m.params.containsKey("fov") && (m.params.get("fov") < 1 || m.params.get("fov") > 170))
                problems.add("camera:" + m.name + ": fov=" + m.params.get("fov") + " is out of range, keep it between 1 and 170");
        }
        if (cameraNames.isEmpty())
            problems.add("no camera markers. name an armor stand camera:main, and save the structure with entities included");
        if (!problems.isEmpty()) throw new CueException("scene " + id + ":\n- " + String.join("\n- ", problems));
        return b.build();
    }

    /** what a camera marker standing at pos sees: the lens at eye height, pitch from its settings or its head */
    public static CamPose camera(Marker m, Vec3 pos, float yaw, float headPitch) {
        return new CamPose(pos.add(0, EYES, 0), yaw, m.params.getOrDefault("pitch", headPitch), m.params.getOrDefault("roll", 0f), m.params.getOrDefault("fov", 0f));
    }

    /** compares names the way people count: seat2 before seat10 */
    public static int natural(String a, String b) {
        int i = 0, j = 0;
        while (i < a.length() && j < b.length()) {
            char x = a.charAt(i), y = b.charAt(j);
            if (Character.isDigit(x) && Character.isDigit(y)) {
                int si = i, sj = j;
                while (i < a.length() && Character.isDigit(a.charAt(i))) i++;
                while (j < b.length() && Character.isDigit(b.charAt(j))) j++;
                String na = a.substring(si, i).replaceFirst("^0+(?=.)", ""), nb = b.substring(sj, j).replaceFirst("^0+(?=.)", "");
                int c = na.length() != nb.length() ? Integer.compare(na.length(), nb.length()) : na.compareTo(nb);
                if (c != 0) return c;
            } else {
                if (x != y) return Character.compare(x, y);
                i++;
                j++;
            }
        }
        int c = Integer.compare(a.length() - i, b.length() - j);
        return c != 0 ? c : a.compareTo(b); // "1" and "01" are still two different names
    }

    private Markers() {}
}
