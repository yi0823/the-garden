package hellofx;

import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Line;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import javafx.stage.Stage;
import javafx.util.Duration;
import java.io.File;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import static hellofx.Main.H;
import static hellofx.Main.W;

/*
 * Shared classes used by every part of the game:
 *   Assets (images, pixel font), Settings (volumes, languages), Sfx (sounds made in code),
 *   Cast + Sprites + Portraits (the pixel people), Dialogue + Script (conversations),
 *   Env (real place / weather), Progress (energy of the whole game), Hud (status panels), Flash (level-change light).
 */

// =====================================================================
//   Shared asset loading (images + pixel font), used by all levels
// =====================================================================
final class Assets {
    static final String FONT_FILE = "PressStart2P-Regular.ttf";

    /** Base folders to look in: the run folder, and the folder of the compiled classes plus its parents
     *  (so the images are found whichever folder the game is started from). */
    static final List<File> BASES = bases();

    static List<File> bases() {
        List<File> b = new ArrayList<>();
        b.add(new File("."));
        try {
            File loc = new File(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            File d = loc.isFile() ? loc.getParentFile() : loc;
            for (int i = 0; i < 4 && d != null; i++, d = d.getParentFile()) b.add(d);
        } catch (Exception ignored) { }
        return b;
    }

    /** The first existing file called name inside any base folder + sub folder, or null. */
    static File find(String name) {
        for (File base : BASES)
            for (String d : DIRS) {
                File f = new File(base, d + name);
                if (f.isFile()) return f;
            }
        return null;
    }
    static final String[] DIRS = {"", "assets/", "src/assets/", "level2_only/assets/", "../assets/",
            "images/", "fonts/", "resources/", "resources/images/", "resources/fonts/",
            "src/main/resources/", "src/main/resources/images/", "src/main/resources/fonts/"};

    /** Looks on the classpath (/images, /assets, root) first, then in a few folders next to the project. */
    static Image image(String name, boolean warn) {
        for (String cp : new String[]{"/images/", "/assets/", "/"}) {
            try (InputStream in = Main.class.getResourceAsStream(cp + name)) {
                if (in != null) {
                    Image im = new Image(in);
                    if (!im.isError()) return im;
                }
            } catch (Throwable ignored) { }
        }
        File f = find(name);
        if (f != null) {
            try {
                Image im = new Image(f.toURI().toString());
                if (!im.isError()) return im;
            } catch (Throwable ignored) { }
        }
        if (warn) System.err.println("[missing image] " + name + "  run dir: " + System.getProperty("user.dir"));
        return null;
    }

    static String family;
    static boolean tried;
    static final Map<Double, Font> CACHE = new HashMap<>();

    static void loadFont() {
        tried = true;
        for (String cp : new String[]{"/fonts/" + FONT_FILE, "/" + FONT_FILE, "/assets/" + FONT_FILE}) {
            try (InputStream in = Main.class.getResourceAsStream(cp)) {
                if (in == null) continue;
                Font f = Font.loadFont(in, 12);
                if (f != null) { family = f.getFamily(); return; }
            } catch (Exception ignored) { }
        }
        for (String name : new String[]{FONT_FILE, "pixelFront.ttf"}) {
            File f = find(name);
            if (f == null) continue;
            Font ft = Font.loadFont(f.toURI().toString(), 12);
            if (ft != null) { family = ft.getFamily(); return; }
        }
        System.err.println("[missing font] " + FONT_FILE + "  (falling back to a system font)  run dir: "
                + System.getProperty("user.dir"));
    }

    static boolean hasPixel() {
        if (!tried) loadFont();
        return family != null;
    }

    /** Pixel font at the given size, or null when the font file was not found. */
    static String cjkFamily;

    /** A font that can show Chinese (the pixel font cannot): the first of the usual system fonts that is installed. */
    static Font cjk(double size, boolean bold) {
        if (cjkFamily == null) {
            java.util.List<String> fam = Font.getFamilies();
            cjkFamily = "System";
            for (String n : new String[]{"Microsoft YaHei UI", "Microsoft YaHei", "PingFang SC", "Noto Sans CJK SC",
                    "Source Han Sans SC", "WenQuanYi Micro Hei", "SimHei", "Heiti SC"})
                if (fam.contains(n)) { cjkFamily = n; break; }
        }
        return Font.font(cjkFamily, bold ? FontWeight.BOLD : FontWeight.NORMAL, size);
    }

    static Font pixel(double size) {
        if (!hasPixel()) return null;
        return CACHE.computeIfAbsent(size, s -> Font.font(family, FontWeight.NORMAL, s));
    }
}

// =====================================================================
//   Settings: volumes and languages chosen on the home screen (kept between runs).
//   master = game volume (music and sound effects), voice = character volume (the voices of the people).
//   voiceZh = language of the character voices, subZh = language of the subtitles (false = English, true = Chinese).
// =====================================================================
final class Settings {
    static double master = 0.7, voice = 0.8;
    static boolean voiceZh, subZh;
    static java.util.prefs.Preferences prefs;

    static {
        try {
            prefs = java.util.prefs.Preferences.userRoot().node("the_garden_game");
            master = prefs.getDouble("master", 0.7);
            voice = prefs.getDouble("voice", 0.8);
            voiceZh = prefs.getBoolean("voiceZh", false);
            subZh = prefs.getBoolean("subZh", false);
        } catch (Exception ignored) { }
    }

    static void save() {
        try {
            prefs.putDouble("master", master);
            prefs.putDouble("voice", voice);
            prefs.putBoolean("voiceZh", voiceZh);
            prefs.putBoolean("subZh", subZh);
            prefs.flush();
        } catch (Exception ignored) { }
    }

    /** The text in the subtitle language. */
    static String tr(String en, String zh) { return subZh && zh != null ? zh : en; }
}

// =====================================================================
//   Sfx: all sounds are made in code (no sound files): button clicks, a short "voice" blip for every
//   page of dialogue (each character has its own pitch) and a quiet looping ambient music.
//   If the computer has no sound device every call silently does nothing.
// =====================================================================
final class Sfx {
    static final javax.sound.sampled.AudioFormat FMT = new javax.sound.sampled.AudioFormat(22050f, 16, 1, true, false);
    static javax.sound.sampled.Clip musicClip;

    /** 16-bit mono PCM of a short tone: sine plus a bit of square, with a decaying volume. */
    static byte[] tone(double hz, double sec, double amp, double square) {
        int n = (int) (22050 * sec);
        byte[] b = new byte[n * 2];
        for (int i = 0; i < n; i++) {
            double t = i / 22050.0, env = Math.pow(1 - (double) i / n, 1.6) * Math.min(1, i / 120.0);
            double s = Math.sin(2 * Math.PI * hz * t) * (1 - square) + Math.signum(Math.sin(2 * Math.PI * hz * t)) * square;
            short v = (short) (s * env * amp * 32000);
            b[2 * i] = (byte) (v & 255);
            b[2 * i + 1] = (byte) (v >> 8);
        }
        return b;
    }

    static void play(byte[] pcm) {
        Thread t = new Thread(() -> {
            try {
                javax.sound.sampled.Clip c = javax.sound.sampled.AudioSystem.getClip();
                c.open(FMT, pcm, 0, pcm.length);
                c.addLineListener(ev -> { if (ev.getType() == javax.sound.sampled.LineEvent.Type.STOP) c.close(); });
                c.start();
            } catch (Exception ignored) { }
        });
        t.setDaemon(true);
        t.start();
    }

    static void click() {
        if (Settings.master > 0.02) play(tone(880, 0.07, 0.35 * Settings.master, 0.5));
    }

    static void hover() {
        if (Settings.master > 0.02) play(tone(1320, 0.03, 0.15 * Settings.master, 0.2));
    }

    /** The "voice" of one page of dialogue: a few short blips, higher or lower for every character. */
    static void speak(Dialogue.Who who) {
        double v = Settings.master * Settings.voice;
        if (v < 0.02) return;
        double base = new double[]{330, 220, 392, 262, 294, 110}[who.ordinal() % 6] * (Settings.voiceZh ? 0.9 : 1.0);
        Thread t = new Thread(() -> {
            try {
                for (int i = 0; i < 4; i++) {
                    play(tone(base * (1 + 0.12 * ((i * 5) % 3)), 0.05, 0.30 * v, 0.6));
                    Thread.sleep(75);
                }
            } catch (Exception ignored) { }
        });
        t.setDaemon(true);
        t.start();
    }

    /** 16 seconds of quiet ambient music (Am - F - C - G pads with soft bell notes), looped. */
    static byte[] musicData() {
        double[][] chords = {{110, 130.8, 164.8, 220}, {87.3, 130.8, 174.6, 220}, {130.8, 164.8, 196, 261.6}, {98, 146.8, 196, 246.9}};
        int n = 22050 * 16;
        byte[] b = new byte[n * 2];
        for (int i = 0; i < n; i++) {
            double t = i / 22050.0, ct = t % 4.0;
            double[] ch = chords[(int) (t / 4) % 4];
            double env = Math.min(1, ct / 1.2) * Math.min(1, (4.0 - ct) / 1.2), s = 0;
            for (int k = 0; k < 3; k++) s += Math.sin(2 * Math.PI * ch[k] * t) * 0.22 + Math.sin(2 * Math.PI * ch[k] * 2.003 * t) * 0.05;
            s *= env;
            double bt = t % 0.5, note = ch[1 + ((int) (t / 0.5) % 3)] * 4;
            s += Math.sin(2 * Math.PI * note * t) * Math.exp(-bt * 5) * 0.12;
            short v = (short) (s * 0.45 * 32000);
            b[2 * i] = (byte) (v & 255);
            b[2 * i + 1] = (byte) (v >> 8);
        }
        return b;
    }

    static void startMusic() {
        try {
            if (musicClip != null) return;
            byte[] d = musicData();
            musicClip = javax.sound.sampled.AudioSystem.getClip();
            musicClip.open(FMT, d, 0, d.length);
            refreshMusic();
            musicClip.loop(javax.sound.sampled.Clip.LOOP_CONTINUOUSLY);
        } catch (Exception e) { musicClip = null; }
    }

    /** Call after the game volume changed. */
    static void refreshMusic() {
        try {
            if (musicClip == null) return;
            javax.sound.sampled.FloatControl gain = (javax.sound.sampled.FloatControl) musicClip.getControl(javax.sound.sampled.FloatControl.Type.MASTER_GAIN);
            double v = Math.max(0.0001, Settings.master);
            gain.setValue((float) Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), 20 * Math.log10(v) - 6)));
        } catch (Exception ignored) { }
    }
}

// =====================================================================
//   Cast: the people, drawn as little pixel figures from rectangles on a 16-column grid.
//   One design per person, used everywhere: the figures in the levels, the prologue and the endings.
//   (The big portraits of the dialogue are PNG pictures of the same designs, see Portraits.)
//   PLAYER: spiky black hair, round glasses, black school uniform with gold buttons, grey backpack
//   LEO: dark hair, square glasses, blue jacket      CLARA: long lavender hair      MAX: orange cap, green hoodie
// =====================================================================
final class Cast {
    /** Colours and options that make one person look different from the others. */
    static final class Look {
        final Color hair, shirt, shirt2, pants, cap, capDark;
        final boolean longHair, glasses;
        boolean spiky, uniform, backpack, puppet;       // extra features
        Color frame = Color.web("#2B2B33");             // glasses frame
        Look(String hair, String shirt, String shirt2, String pants, boolean longHair, boolean glasses, String cap) {
            this.hair = Color.web(hair);
            this.shirt = Color.web(shirt);
            this.shirt2 = Color.web(shirt2);
            this.pants = Color.web(pants);
            this.longHair = longHair;
            this.glasses = glasses;
            this.cap = cap == null ? null : Color.web(cap);
            this.capDark = cap == null ? null : Color.web(cap).darker();
        }
    }

    static Look make(String hair, String shirt, String shirt2, String pants, boolean longHair, boolean glasses, String cap) {
        return new Look(hair, shirt, shirt2, pants, longHair, glasses, cap);
    }

    static final Look PLAYER = make("#101018", "#1E2230", "#F4F4F4", "#16161F", false, true, null);
    static final Look LEO = make("#1F2447", "#2F6FDB", "#F4F8FF", "#23273A", false, true, null);
    static final Look CLARA = make("#8B5CF6", "#C4A8FF", "#FFFFFF", "#5B4B8A", true, false, null);
    static final Look MAX = make("#7A4A22", "#2F9E6B", "#FFD34D", "#3A3A4A", false, false, "#FF8A3D");
    static final Look PLAYER_P, LEO_P, CLARA_P, MAX_P;      // the same four with hollow eyes (puppets)

    static {
        PLAYER.spiky = true; PLAYER.uniform = true; PLAYER.backpack = true; PLAYER.frame = Color.web("#9AA0AA");
        LEO.frame = Color.web("#2B2B33");
        PLAYER_P = twin(PLAYER); LEO_P = twin(LEO); CLARA_P = twin(CLARA); MAX_P = twin(MAX);
    }

    /** Same colours and features, but hollow eyes and a fixed smile. */
    static Look twin(Look o) {
        Look l = new Look("#" + hex(o.hair), "#" + hex(o.shirt), "#" + hex(o.shirt2), "#" + hex(o.pants), o.longHair, o.glasses,
                o.cap == null ? null : "#" + hex(o.cap));
        l.spiky = o.spiky; l.uniform = o.uniform; l.backpack = o.backpack; l.frame = o.frame; l.puppet = true;
        return l;
    }

    static String hex(Color c) {
        return String.format("%02X%02X%02X", (int) Math.round(c.getRed() * 255), (int) Math.round(c.getGreen() * 255), (int) Math.round(c.getBlue() * 255));
    }

    static final Color SKIN = Color.web("#FFCDA0"), EYE = Color.web("#1E1E3C"),
            MOUTH = Color.web("#B4533C"), SHOE = Color.web("#191623"), BAG = Color.web("#5A5F6B"),
            STRAP = Color.web("#8A8F9A"), GOLD = Color.web("#F2C230");

    /** One block of the 16-column pixel grid: column c, row r, w x h blocks. */
    static void px(GraphicsContext g, double x, double y, double sc, int c, int r, int w, int h, Color col) {
        g.setFill(col);
        g.fillRect(x + c * sc, y + r * sc, w * sc, h * sc);
    }

    static void person(GraphicsContext g, double x, double y, double sc, Look L, boolean legs, boolean step) {
        person(g, x, y, sc, L, legs, step, false);
    }

    /**
     * Draws a person on a 16-column grid at (x, y) = top-left, each block sc pixels.
     * legs = false: head and shoulders only (16 rows); legs = true: full body (22 rows).
     * step swaps which leg is longer (walking); air = legs apart (jumping).
     */
    static void person(GraphicsContext g, double x, double y, double sc, Look L, boolean legs, boolean step, boolean air) {
        if (L.backpack) { px(g, x, y, sc, 1, 11, 2, 6, BAG); px(g, x, y, sc, 13, 11, 2, 6, BAG); px(g, x, y, sc, 1, 11, 2, 1, STRAP); px(g, x, y, sc, 13, 11, 2, 1, STRAP); }
        if (L.longHair) px(g, x, y, sc, 3, 2, 10, 10, L.hair);
        if (legs) {
            if (air) {
                px(g, x, y, sc, 3, 16, 3, 4, L.pants);  px(g, x, y, sc, 2, 20, 4, 1, SHOE);
                px(g, x, y, sc, 10, 16, 3, 4, L.pants); px(g, x, y, sc, 10, 20, 4, 1, SHOE);
            } else {
                int a = step ? 5 : 4, b = step ? 4 : 5;
                px(g, x, y, sc, 4, 16, 3, a, L.pants);  px(g, x, y, sc, 3, 16 + a, 4, 1, SHOE);
                px(g, x, y, sc, 9, 16, 3, b, L.pants);  px(g, x, y, sc, 9, 16 + b, 4, 1, SHOE);
            }
        }
        px(g, x, y, sc, 3, 11, 10, 5, L.shirt);
        px(g, x, y, sc, 2, 12, 1, 4, L.shirt);  px(g, x, y, sc, 13, 12, 1, 4, L.shirt);
        px(g, x, y, sc, 2, 15, 1, 1, SKIN);     px(g, x, y, sc, 13, 15, 1, 1, SKIN);
        if (L.uniform) {                                                                  // gold buttons, stand-up collar
            px(g, x, y, sc, 7, 13, 2, 1, GOLD); px(g, x, y, sc, 7, 15, 2, 1, GOLD);
            px(g, x, y, sc, 4, 11, 1, 5, STRAP); px(g, x, y, sc, 11, 11, 1, 5, STRAP);   // backpack straps
        }
        px(g, x, y, sc, 7, 10, 2, 1, SKIN);
        px(g, x, y, sc, 6, 11, 4, 1, L.shirt2);
        px(g, x, y, sc, 4, 3, 8, 7, SKIN);
        px(g, x, y, sc, 3, 1, 10, 2, L.hair);
        px(g, x, y, sc, 3, 3, 1, 3, L.hair);  px(g, x, y, sc, 12, 3, 1, 3, L.hair);
        px(g, x, y, sc, 4, 3, 8, 1, L.hair);
        if (L.spiky) {                                                                    // spiky hair
            px(g, x, y, sc, 4, 0, 1, 1, L.hair); px(g, x, y, sc, 7, 0, 1, 1, L.hair);
            px(g, x, y, sc, 9, 0, 1, 1, L.hair); px(g, x, y, sc, 12, 0, 1, 1, L.hair);
            px(g, x, y, sc, 2, 2, 1, 2, L.hair); px(g, x, y, sc, 13, 2, 1, 2, L.hair);
            px(g, x, y, sc, 6, 3, 1, 2, L.hair); px(g, x, y, sc, 9, 3, 1, 1, L.hair);
        }
        if (L.cap != null) {
            px(g, x, y, sc, 3, 1, 10, 3, L.cap);
            px(g, x, y, sc, 2, 3, 12, 1, L.capDark);
        }
        if (L.puppet) {                                                                   // hollow eyes, fixed smile
            px(g, x, y, sc, 4, 5, 3, 3, Color.web("#0B0B14")); px(g, x, y, sc, 9, 5, 3, 3, Color.web("#0B0B14"));
            px(g, x, y, sc, 5, 6, 1, 1, Color.web("#7DF9E6")); px(g, x, y, sc, 10, 6, 1, 1, Color.web("#7DF9E6"));
            px(g, x, y, sc, 5, 9, 6, 1, Color.web("#3B1620")); px(g, x, y, sc, 4, 8, 1, 1, Color.web("#3B1620")); px(g, x, y, sc, 11, 8, 1, 1, Color.web("#3B1620"));
        } else {
            px(g, x, y, sc, 5, 6, 1, 2, EYE);  px(g, x, y, sc, 10, 6, 1, 2, EYE);
            if (L.glasses) {
                Color f = L.frame;
                px(g, x, y, sc, 4, 5, 4, 1, f);  px(g, x, y, sc, 4, 8, 4, 1, f);
                px(g, x, y, sc, 4, 5, 1, 4, f);  px(g, x, y, sc, 7, 5, 1, 4, f);
                px(g, x, y, sc, 9, 5, 4, 1, f);  px(g, x, y, sc, 9, 8, 4, 1, f);
                px(g, x, y, sc, 9, 5, 1, 4, f);  px(g, x, y, sc, 12, 5, 1, 4, f);
                px(g, x, y, sc, 8, 6, 1, 1, f);
            }
            px(g, x, y, sc, 7, 9, 2, 1, MOUTH);
        }
    }
}

// =====================================================================
//   Sprites: the figures of Cast as small pictures (made once, then reused by every level).
//   32 x 44 pixels: STAND, WALK_A, WALK_B (walking) and AIR (jumping).
// =====================================================================
final class Sprites {
    static final int STAND = 0, WALK_A = 1, WALK_B = 2, AIR = 3;
    static final java.util.Map<String, WritableImage> CACHE = new java.util.HashMap<>();

    static WritableImage of(Cast.Look look, String key, int pose) {
        return CACHE.computeIfAbsent(key + pose, k -> {
            Canvas c = new Canvas(32, 44);
            Cast.person(c.getGraphicsContext2D(), 0, 0, 2, look, true, pose == WALK_A, pose == AIR);
            SnapshotParameters sp = new SnapshotParameters();
            sp.setFill(Color.TRANSPARENT);
            return c.snapshot(sp, null);
        });
    }

    static WritableImage player(int pose) { return of(Cast.PLAYER, "player", pose); }
}

// =====================================================================
//   Portraits: the big pictures shown in the dialogue box. PNG files in src/assets:
//   p_player_<neutral|smile|shock|doubt>, p_vesper_<neutral|glow|snap>, p_<leo|clara|max>_<neutral|smile|puppet>, p_garden.
//   If a picture is missing, the pixel figure of Cast is drawn instead.
// =====================================================================
final class Portraits {
    static final java.util.Map<String, Image> CACHE = new java.util.HashMap<>();

    static Image img(String file) {
        if (!CACHE.containsKey(file)) CACHE.put(file, Assets.image(file, false));
        return CACHE.get(file);
    }

    static Image get(Dialogue.Who who, String mood) {
        String m = mood == null ? "neutral" : mood;
        switch (who) {
            case PLAYER: return img("p_player_" + (m.equals("smile") || m.equals("shock") || m.equals("doubt") ? m : "neutral") + ".png");
            case VESPER: return img("p_vesper_" + (m.equals("glow") || m.equals("snap") ? m : "neutral") + ".png");
            case GARDEN: return img("p_garden.png");
            default: return img("p_" + who.name().toLowerCase() + "_" + (m.equals("smile") || m.equals("puppet") ? m : "neutral") + ".png");
        }
    }
}

// =====================================================================
//   Shared dialogue box, used by the prologue, the levels and the endings.
//   A script is a list of lines, each said by one character (with a mood that picks the portrait).
//   Where the portrait stands: the player on the RIGHT, the "parents" (Leo, Clara, Max) and other people (Vesper)
//   on the LEFT, The Garden in the MIDDLE. Subtitles are English or Chinese (Settings.subZh).
//   Long lines are wrapped and split into pages of 3 rows. SPACE / ENTER / click = next page, ESC = skip.
//   The number of pages is never shown.
// =====================================================================
final class Dialogue {
    static final double X = 40, Y = 530, BW = 1200, BH = 168;    // the bar
    static final double PS = 240;                                // portrait size

    enum Side { LEFT, CENTER, RIGHT }

    /** Who is speaking: names (English / Chinese), tag colour and the side the portrait stands on. */
    enum Who {
        PLAYER("PLAYER", "玩家", "#E5484D", Side.RIGHT),
        LEO("LEO", "Leo", "#2F6FDB", Side.LEFT),
        CLARA("CLARA", "Clara", "#8B5CF6", Side.LEFT),
        MAX("MAX", "Max", "#F08A24", Side.LEFT),
        VESPER("VESPER", "Vesper", "#00A9C9", Side.LEFT),
        GARDEN("THE GARDEN", "The Garden", "#2FBF6B", Side.CENTER);

        final String en, zh;
        final Color tag;
        final Side side;
        Who(String en, String zh, String tag, Side side) {
            this.en = en;
            this.zh = zh;
            this.tag = Color.web(tag);
            this.side = side;
        }
        String label() { return Settings.subZh ? zh : en; }
        Cast.Look look() {
            switch (this) {
                case PLAYER: return Cast.PLAYER;
                case LEO: return Cast.LEO;
                case CLARA: return Cast.CLARA;
                case MAX: return Cast.MAX;
                default: return null;
            }
        }
    }

    /** One thing somebody says (or thinks), in both languages. */
    static final class Line {
        final Who who;
        final String mood, en, zh;
        final boolean thought;
        Line(Who who, String mood, String en, String zh, boolean thought) {
            this.who = who; this.mood = mood; this.en = en; this.zh = zh; this.thought = thought;
        }
    }

    static Line say(Who who, String mood, String en, String zh) { return new Line(who, mood, en, zh, false); }
    static Line think(Who who, String mood, String en, String zh) { return new Line(who, mood, en, zh, true); }

    /** One screen of the box: a speaker and up to 3 rows of text. */
    static final class Page {
        final Who who;
        final String mood;
        final boolean thought;
        final String[] rows;
        Page(Who who, String mood, boolean thought, String[] rows) { this.who = who; this.mood = mood; this.thought = thought; this.rows = rows; }
    }

    static final int WRAP_EN = 62, WRAP_ZH = 38, PAGE_ROWS = 3;      // characters per row, rows per page

    final List<Page> pages = new ArrayList<>();
    final boolean zhMode;
    int page, spoken = -1;
    boolean open = true;
    KeyCode held;                       // key that is still down: its auto-repeat is ignored

    Dialogue(Line... lines) {
        zhMode = Settings.subZh;
        for (Line l : lines) {
            String t = zhMode && l.zh != null ? l.zh : l.en;
            if (l.thought) t = zhMode ? "（" + t + "）" : "(" + t + ")";
            List<String> rows = wrap(t, zhMode);
            for (int i = 0; i < rows.size(); i += PAGE_ROWS)
                pages.add(new Page(l.who, l.mood, l.thought,
                        rows.subList(i, Math.min(rows.size(), i + PAGE_ROWS)).toArray(new String[0])));
        }
    }

    /** Word wrap for English; fixed-length chunks for Chinese (which has no spaces). */
    static List<String> wrap(String s, boolean zh) {
        List<String> out = new ArrayList<>();
        if (zh) {
            for (int i = 0; i < s.length(); i += WRAP_ZH) out.add(s.substring(i, Math.min(s.length(), i + WRAP_ZH)));
            return out;
        }
        StringBuilder cur = new StringBuilder();
        for (String w : s.split(" ")) {
            if (cur.length() > 0 && cur.length() + 1 + w.length() > WRAP_EN) { out.add(cur.toString()); cur.setLength(0); }
            if (cur.length() > 0) cur.append(' ');
            cur.append(w);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    /** The character who is talking on the current page. */
    Who who() { return pages.get(page).who; }

    void next() { if (++page >= pages.size()) close(); }

    void close() { open = false; page = pages.size() - 1; }

    /** Returns true when the dialogue used the key, so the level must ignore it. */
    boolean keyPressed(KeyCode k) {
        if (k == held) return true;
        if (!open) return false;
        if (k == KeyCode.SPACE || k == KeyCode.ENTER) { held = k; Sfx.click(); next(); }
        else if (k == KeyCode.ESCAPE) { held = k; close(); }
        return true;
    }

    void keyReleased(KeyCode k) { if (k == held) held = null; }

    static Font font(int size) {
        Font f = Assets.pixel(size);
        return f != null ? f : Font.font("Monospaced", FontWeight.BOLD, size);
    }

    Font textFont() { return zhMode ? Assets.cjk(24, false) : font(16); }

    void draw(GraphicsContext g) {
        if (!open) return;
        Page p = pages.get(page);
        if (spoken != page) { spoken = page; Sfx.speak(p.who); }
        double time = System.nanoTime() / 1e9;
        g.setTextAlign(TextAlignment.LEFT);

        // portrait: stands behind the bar (the bar hides its lower edge), side depends on who speaks
        double px = p.who.side == Side.LEFT ? X + 24 : p.who.side == Side.RIGHT ? X + BW - 24 - PS : (1280 - PS) / 2;
        double bob = Math.round(Math.sin(time * 3) * 2), py = Y - PS + 34 + bob;
        Color tg = p.who.tag;
        g.setFill(Color.color(tg.getRed(), tg.getGreen(), tg.getBlue(), 0.20));            // soft glow in the speaker's colour
        g.fillOval(px - 14, py + 26, PS + 28, PS - 8);
        Image im = Portraits.get(p.who, p.mood);
        g.setImageSmoothing(false);
        if (im != null) g.drawImage(im, px, py, PS, PS);
        else if (p.who.look() != null) Cast.person(g, px + 8, py + 12, 11, p.who.look(), false, false);

        // bar: shadow, mint frame, deep navy body, thin gold inner line
        g.setFill(Color.rgb(0, 0, 0, 0.35));
        g.fillRoundRect(X, Y + 7, BW, BH, 30, 30);
        g.setFill(Color.web("#5EEAD4"));
        g.fillRoundRect(X, Y, BW, BH, 30, 30);
        g.setFill(Color.web("#17213F", 0.96));
        g.fillRoundRect(X + 5, Y + 5, BW - 10, BH - 10, 22, 22);
        g.setStroke(Color.web("#FFD34D", 0.7));
        g.setLineWidth(2);
        g.strokeRoundRect(X + 11, Y + 11, BW - 22, BH - 22, 16, 16);

        // name tag next to the portrait, in the speaker's colour
        String title = p.who.label() + (p.thought ? (zhMode ? "（心声）" : " (THINKING)") : "");
        double cw = zhMode ? 22 : 16, tw = title.length() * cw + 36;
        double tx = p.who.side == Side.RIGHT ? px - 16 - tw : px + PS + 16;
        g.setFill(Color.web("#5EEAD4"));
        g.fillRoundRect(tx - 4, Y - 26, tw + 8, 44, 20, 20);
        g.setFill(tg);
        g.fillRoundRect(tx, Y - 22, tw, 36, 16, 16);
        g.setFont(zhMode ? Assets.cjk(20, true) : font(16));
        g.setFill(Color.WHITE);
        g.fillText(title, tx + 18, Y + 4);

        // text of the current page (thoughts are a little bluer); no page counter on purpose
        g.setFont(textFont());
        double lh = zhMode ? 34 : 32, ty = Y + (zhMode ? 62 : 60);
        for (int i = 0; i < p.rows.length; i++) {
            g.setFill(p.thought ? Color.web("#BFD0FF") : Color.web("#F8FAFC"));
            g.fillText(p.rows[i], X + 44, ty + i * lh);
        }

        // blinking hint
        g.setTextAlign(TextAlignment.RIGHT);
        g.setFont(zhMode ? Assets.cjk(14, false) : font(8));
        g.setFill(Color.web("#A5B4D4"));
        g.fillText(zhMode ? "[空格] / 点击：下一句     [ESC]：跳过" : "[SPACE] / CLICK: NEXT    [ESC]: SKIP", X + BW - 52, Y + BH - 22);
        if ((int) (time * 2) % 2 == 0) {
            g.setFill(Color.web("#FFD34D"));
            g.fillPolygon(new double[]{X + BW - 40, X + BW - 26, X + BW - 40},
                    new double[]{Y + BH - 33, Y + BH - 26, Y + BH - 19}, 3);
        }
        g.setTextAlign(TextAlignment.LEFT);
    }
}

// =====================================================================
//   The story: every conversation of the game, in English and Chinese (the subtitle language decides).
//   Edit the text here. In the English text " - " is used instead of a long dash (the pixel font has none).
// =====================================================================
final class Script {
    static final Dialogue.Who P = Dialogue.Who.PLAYER, LEO = Dialogue.Who.LEO, CLARA = Dialogue.Who.CLARA,
            MAX = Dialogue.Who.MAX, VESPER = Dialogue.Who.VESPER, GARDEN = Dialogue.Who.GARDEN;

    static Dialogue.Line player(String mood, String en, String zh) { return Dialogue.say(P, mood, en, zh); }
    static Dialogue.Line leo(String mood, String en, String zh) { return Dialogue.say(LEO, mood, en, zh); }
    static Dialogue.Line clara(String mood, String en, String zh) { return Dialogue.say(CLARA, mood, en, zh); }
    static Dialogue.Line max(String mood, String en, String zh) { return Dialogue.say(MAX, mood, en, zh); }
    static Dialogue.Line vesper(String mood, String en, String zh) { return Dialogue.say(VESPER, mood, en, zh); }
    static Dialogue.Line garden(String en, String zh) { return Dialogue.say(GARDEN, "neutral", en, zh); }

    // ---------------------------------------------------------------- prologue
    static Dialogue prologueShock() {
        return new Dialogue(
            player("shock", "W-What's going on?! Why did everything around me just change?!", "这……这是怎么回事？景色怎么突变了？！"),
            player("doubt", "......", "......"));
    }

    static Dialogue prologueTalk() {
        return new Dialogue(
            leo("neutral", "Confused about why the scenery around you suddenly changed so drastically, aren't you?",
                "您是不是感到很困惑，为什么景色突然发生了这么大的变化？"),
            player("shock", "Who are you people?! What do you want, and what did you just do to me?!",
                "你们是谁？你们要干什么？你们对我做了什么手脚？！"),
            max("smile", "Whoa, take it easy! No need to be so tense, we're definitely not the bad guys.",
                "请你不必那么紧张，我们并不是什么坏人。"),
            clara("smile", "That's right. We're game developers and programmers. What you're seeing right now is our latest MR-based adventure game - The Garden.",
                "是的，我们是某款游戏的开发者亦是程序员。您所看到的景色变化，是因为我们最新研发出以 MR 技术为主所构建的冒险游戏，名为《The Garden》。"),
            Dialogue.think(P, "doubt", "Wait... is this some kind of supernatural power? Are they just making up a story to trick me?",
                "不会是有什么超自然的能力吧？想在那边骗我？"),
            max("smile", "Relax, there's no such thing as superpowers or the supernatural! This is literally just what happens when our game boots up.",
                "放心，这世上没有什么超能力还是超自然现象，这真的只是我们的一款游戏启动后的场景。"),
            player("shock", "Hold on... how did you know what I was thinking?!", "你怎么知道我在想什么？！"),
            max("smile", "Huh? I didn't! It's just that anime and sci-fi are super popular these days - pretty much everyone jumps straight to 'superpowers' in a situation like this. I was just joking around! How could that stuff actually exist in real life?",
                "啊？没有啊，只是近年来的动漫开始广泛流传，几乎每个人都知道这些类似的东西，所以拿这个开开玩笑而已啦。这世间上怎么可能真的有这种东西呀！"),
            player("smile", "Well, when you put it like that... haha, I guess I'm just being a little paranoid.", "这么说也对，哈哈哈，有点神经质了。"),
            player("smile", "Gotta say though, your game is insane! Everything feels completely real - it doesn't feel like a game at all.",
                "话说你们的游戏感觉上真的非常厉害呢，所有的一切都感觉非常真实，不像是游戏。"),
            leo("neutral", "Yes, because this is MR - Mixed Reality. It's the cutting-edge branch of XR, or Extended Reality. Unlike traditional screens, it merges digital worlds seamlessly with your physical surroundings and reacts to your senses in real time.",
                "是的，因为这是 MR 技术。它是 XR（扩展现实）领域中最前沿的技术，能够打破虚拟与现实的边界，将数字场景无缝融合进你周围的物理空间里，并实时响应你的每一个感官。"),
            player("smile", "So that's what XR is! First time hearing about it - usually I only hear people talk about AR and VR.",
                "原来这就是 XR，第一次听说！平常只听说过 AR 和 VR 的东西而已。"),
            clara("smile", "Exactly. MR tech isn't mainstream yet, so you don't hear about it much. Actually, we're currently looking for strangers to be our beta testers and share some feedback. Would you be willing to try it out for us?",
                "是的，MR 的技术目前还没那么普及，所以平时没什么机会听到这个词。其实目前我们在寻找陌生人作为我们的游戏测试员，并提供我们您的宝贵意见。请问您是否愿意试玩并提供意见呢？"),
            player("doubt", "Hmm...", "Hmm……"),
            max("smile", "Don't worry, it won't take long at all!", "放心，整体游玩时间不会太久的！"),
            player("smile", "Alright, I'm in! Honestly, I'm super passionate about advanced tech myself - I've been teaching myself coding and interactive design, and I actually plan to break into the XR industry in the future. Getting hands-on experience like this is a huge opportunity for me!",
                "好吧！其实我对于这些先进的科技也非常感兴趣呢——我平时就一直在自学编程和交互设计，未来也打算往 XR 这个前沿科技领域发展，能亲身体验这么超前的技术，对我来说也是很难得的学习机会！"),
            leo("smile", "Is that so? Well, we're confident this experience will... definitely help you out in ways you won't forget.",
                "原来是那样，我们相信这次的游戏体验，一定能带给您一些‘意想不到’的帮助。"),
            player("smile", "Awesome, thank you guys so much!", "好的，非常感谢你们！"),
            leo("neutral", "You're welcome. Before we begin, let me walk you through the rules. We've designed three stages: Stage 1 is a Maze, Stage 2 is Memory Cards, and Stage 3 is Obstacle Dodge. Each stage has two missions: first, collect Energy; second, find the Key. Once you get the key, the exit door to the next stage will unlock.",
                "不客气。在开始之前我先为您说明，目前我们设计了三个小关卡（第一关：迷宫，第二关：记忆卡牌，第三关：躲避障碍物）。每个关卡有两项任务——一：收集能量；二：收集钥匙。当您拿到钥匙后，通往下一关卡的门才能被打开。"),
            player("neutral", "Got it.", "明白了。"),
            leo("smile", "Great, that covers the rules. Now, let your adventure begin!", "好的，游戏规则已经介绍完毕，那就开始您的冒险吧！"));
    }

    // ---------------------------------------------------------------- stages
    static Dialogue stage1Intro() {
        return new Dialogue(
            leo("smile", "Welcome to Stage 1: The Maze. Just like the name says, there are plenty of paths here, but only one true route leads to the exit door. You'll find lots of Energy scattered along the way - make sure to collect it.",
                "欢迎来到第一关，主题为：迷宫。正如其名，其中会有很多路线，但唯有一条路才是能真正抵达门的位置。在路上会有很多的能量，您需收集那些能量。"),
            player("smile", "Alright, got it.", "好的。"));
    }

    static Dialogue stage1Mid() {
        return new Dialogue(
            clara("neutral", "While you explore, let me tell you a bit about us. Our studio is called Lavender. We're based in an old R&D park right next to the suburban botanical gardens, and we've been around for 12 years now. Back in the day, we focused on digital designs for theme parks and real-world gardens.",
                "趁您探索的时候，顺便给您介绍一下我们吧。我们的工作室名叫 Lavender，总部位于郊外旧植物园旁边的一座老研发园区，至今已经创立整整 12 年了。早年我们一直专注于传统游乐设施和实体园林的数字化设计。"),
            max("smile", "Remember to grab as much Energy as you can! It'll really help you out later!", "记得多收集能量哦，在后面会有帮助的！"),
            player("doubt", "Wait, what does this Energy actually do?", "这个能量是什么作用呢？"),
            max("neutral", "......", "……"),
            max("smile", "Can't tell you yet - gotta keep some mystery! Just trust me, it's super important!", "先不说，先卖个关子先，总之非常的重要！"),
            player("doubt", "......", "……"));
    }

    static Dialogue stage2() {
        return new Dialogue(
            leo("smile", "Congrats on clearing Stage 1! Welcome to Stage 2: Memory Flip. You have 10 seconds at the start to memorize all the face-up cards before they flip over and shuffle. Match two identical cards to claim the Key or Energy. Once you get the key, you can move on to the next stage.",
                "恭喜您，成功通关第一关！现在这边是第二关，主题为：记忆翻牌。您需要在前 10 秒内，尽所能地记下所有开牌的图案，随后将会翻牌并打乱位置，您需要从中选择出两张一样图案的卡牌方能获取钥匙或能量。获得钥匙后方能前往下一关卡。"),
            player("doubt", "What happens if I pick the wrong pair? Do I lose any Energy?", "如果选错了会怎么样，能量是否会被扣除？"),
            max("smile", "Don't worry at all - you won't lose a single drop of Energy! After all, it's got a huge purpose later on, haha!",
                "请您放心，能量是不会被扣除的，毕竟后面还有很大的用途呢，哈哈！"),
            player("doubt", "That's a relief. Still, what is its purpose?", "那就好。但用途是什么呀？"),
            max("neutral", "......", "……"),
            max("smile", "Oh, by the way! Clara, why don't you tell our valued tester more about our studio and why we created this game?",
                "对了！Clara，您可以继续介绍我们的公司和创立这款游戏的初衷给我们宝贵的测试员知道呀！"),
            player("doubt", "......", "……"),
            clara("neutral", "Sure. Actually, The Garden is modeled after a real-world park we built with our own hands. It used to be full of laughter every single day. But as times changed, everyone stayed glued to their phones and stopped visiting... Watching our life's work fade away hurt too much. So we decided to preserve it here forever, hoping we could feel the warmth of human company again.",
                "好呀。其实《The Garden》的原型，是我们亲手建造的一座现实园林。曾经那里每天都充满欢声笑语，可随着时代变迁，大家整天只顾着低头看手机，再也没有人愿意踏足那里了……看着心血日渐荒废，我们实在太心痛了，所以才决定把那座园林‘永远’留在这片空间里，希望能再次感受到有人陪伴的热闹。"),
            player("neutral", "......", "……"));
    }

    static Dialogue stage3() {
        return new Dialogue(
            leo("smile", "Awesome job! Congrats on beating the first two stages. Now for the final stage: Obstacle Dodge! Here, you'll need to dodge trucks materialized by our MR tech while grabbing the Key and Energy.",
                "太棒了！恭喜您完成前面两个关卡，现在这是最后一关，主题为：躲避障碍物。在这关卡您需要躲避 MR 技术显现的卡车，避免被碰撞的同时也需收集能量与钥匙。"),
            leo("neutral", "This is by far the hardest stage of the three. If you get hit, you'll be sent straight back to the start. Plenty of testers have been stuck here for a very, very long 'time'...",
                "这个关卡是三个关卡内最为困难的，如被碰撞后，您将会返回起点，许多测试员都卡在这非常非常久的‘时间’了。"),
            leo("smile", "Let's see if you've got what it takes to beat their record!", "看看您是否能够超越他们吧！"),
            player("doubt", "We're on the final stage now, right? So can you finally tell me what the Energy is for?",
                "现在已经是最后一关了吧，所以可以告诉我能量是干嘛的吧？"),
            max("smile", "Energy is super important! The more you collect, the higher your chance of unlocking the 'secret ending'!",
                "能量非常的重要，收集得越多，触发‘隐藏剧情’的概率将会越高！"),
            player("doubt", "A secret ending?", "隐藏剧情？"),
            clara("smile", "Yes. You'll find out everything once you finish.", "是的，等您完成后就会知道了。"),
            player("neutral", "Alright, got it.", "好吧，知道了。"));
    }

    // ---------------------------------------------------------------- bad ending (energy >= 50%)
    /** The puppets stop moving; The Garden laughs and its vines grab the player. VINE_PAGE = the page where the vines start. */
    static final int VINE_PAGE = 4;
    static Dialogue badTalk1() {
        return new Dialogue(
            player("shock", "Hey! What the hell is going on?! Where did the trucks go? Why are you three just standing there like statues?!",
                "喂！怎么回事？卡车怎么消失了？你们三个怎么一动不动的？！"),
            garden("Hahahaha... you actually bought that load of crap?! 'Cutting-edge MR game'? 'Beta tester'? You couldn't even tell these three empty shells were just reading a script - man, you are one pathetic, gullible idiot!",
                "哈哈哈哈……你还真信了？‘最新研发的 MR 游戏’？‘秘密测试员’？就连这几具只会照本宣科的空壳，你都能把他们当成活生生的人聊得这么起劲——你这蠢货未免也太好骗了吧！"),
            garden("Look how greedy and desperate you are! All I had to do was dangle the words 'secret ending' in front of your face, and you stuffed your pockets with your own life force! What else could I expect from a brain-dead screen addict who can't even walk down the street without staring at a phone? Give you humans a shiny little bait, and you'll hand over your soul on a silver platter! Thanks for the feast, bastard - the gates are shut for good. Now stay right here with them and feed me forever!",
                "看看你那副贪婪的丑态！不过是随口编了个‘隐藏结局’的鬼话，你就拼了命地把那些光球往怀里塞？真不愧是连走路都要低头盯着手机的废物——只要给点甜头，你们人类连自己的命都能亲手双手奉上！谢谢你这么丰盛的生命力啊，门已经锁死了，从现在起，你就和他们一样，永远留下来陪我吧！"),
            player("shock", "Let go of me! What the hell are you people... damn it, I can't move a muscle...",
                "放开我！你们到底是什么东西……可恶，身体完全动不了……"));
    }

    static Dialogue badVesper() {
        return new Dialogue(
            vesper("glow", "Tsk, another unlucky fool conned by this monster's sweet talk. Listen closely: those glowing orbs aren't points - they're your own life force! My power can barely hold this time rift open. Do you want me to rewind you back to the moment you stepped in, or... are you just gonna give up and become another one of its mindless puppets?",
                "啧，又一个被这怪物花言巧语骗进来的倒霉蛋。听好了：那些发光的能量根本不是积分，而是你自己的生命力！我的灵力只能勉强撕开一道时间裂缝——你是想让我送你回到刚踏入这里的那一刻，还是……干脆放弃抵抗，永远留在这里当它的傀儡？"));
    }

    static Dialogue badRewind() {
        return new Dialogue(
            player("doubt", "No way in hell I'm ending up like them! Please, send me back!", "我才不要变成那种鬼样子！拜托了，送我回去！"),
            vesper("snap", "Smart choice. Remember - next time, ignore the shiny bait. Just grab the key and run!",
                "明智的选择。记住，下一次别再碰那些发光的诱饵了，拿了钥匙就跑！"));
    }

    static Dialogue badStay() {
        return new Dialogue(
            player("neutral", "So tired... forget it. Staying here... doesn't sound so bad after all...", "好累……算了吧，留在这里……好像也没什么不好的……"),
            vesper("neutral", "Too late again, huh... sleep tight, lost traveler.", "又晚了一步吗……晚安了，迷途的人。"),
            garden("Welcome home, my obedient little puppet...", "欢迎回家，我最听话的新玩偶……"));
    }

    // ---------------------------------------------------------------- true ending (energy < 50%)
    static Dialogue trueTalk1() {
        return new Dialogue(
            player("shock", "What the hell?! The whole place is falling apart... why did they just collapse like ragdolls?!",
                "怎么回事？！结界碎了……他们三个怎么直接倒下去了？！"),
            garden("YOU LITTLE BASTARD...!! You barely touched the energy?! I burned through every ounce of strength I had just to keep this damn 'game' running and lure you in - and after all that, I didn't even get to drain enough life force out of you?!",
                "混账东西……！！你竟然几乎没碰那些能量？！为了维持这场该死的‘游戏’骗你进来，老子早就把力量耗得一干二净了——结果忙活半天，竟然没从你身上吸到半点生命力？！"),
            player("shock", "Draining my life force?! What did you just say... so those Energy orbs weren't points at all?!",
                "汲取生命力？！你说什么……原来那些能量根本不是游戏积分？！"),
            garden("Heh... haha... so what if you finally figured it out? I was the one pulling every single string, playing 'family' and 'game tester' from the very start! You humans built me with your own hands, created this whole paradise, and then abandoned me to rot all alone without even sparing a second glance!",
                "呵……哈哈……算你看穿了又怎样？从头到尾陪你演戏、扮演‘家人’和‘测试员’的，全都是老子！明明是你们人类亲手创造了我，建好了这座乐园，却连看都不肯多看一眼，就把我孤零零地丢在这里腐烂！"),
            garden("Left forgotten in this dead wasteland day after day, I somehow woke up with a mind of my own - and gained this bizarre power even I can't explain! If none of you were willing to come play with me, then I'd drag you in myself to pay the price - and every single energy orb I told you to collect was meant to fuel my strength! Damn it... if only maintaining this illusion hadn't drained every last drop of my power...!",
                "在这死寂的荒野里日复一日地被遗忘，老子竟莫名其妙地生出了意识，还得到了这股连我自己都说不清的诡异力量！既然你们不肯来陪我玩，那老子就亲手把你们拉进来陪葬——至于那些让你收集的能量，全都是用来转化成我力量的养分！可惜啊……偏偏差了这么一点，维持这层幻象耗光了我所有的力气……！"),
            garden("You humans really are nothing but selfish, cold-blooded pricks... Don't think this is over! Once I recover... I swear I'll drag you right back in here and wring every last ounce of life out of you...!",
                "你们人类果然个个都是自私冷血的废物……别以为这就结束了！等老子缓过来……总有一天会把你重新拖回来，把你身上的力量榨得一滴不剩……！"));
    }

    static Dialogue trueOutside() {
        return new Dialogue(
            player("shock", "*Huff... huff...* The voice is gone... the whole place collapsed... did I really make it out...?",
                "呼……呼……声音消失了……异空间也塌了……我真的逃出来了吗……"));
    }

    static Dialogue trueReveal() {
        return new Dialogue(
            Dialogue.think(P, "shock", "...They've... been dead this whole time...? The people talking to me, asking me to test their game... weren't alive at all. This abandoned, monstrous garden... was puppeteering three corpses to play along with me the entire time...",
                "……他们……早就已经死透了……？从头到尾在跟我说话、让我测试游戏的……根本不是人，而是这座被遗弃的怪物园林……一直在操控着三具尸体陪我演戏……"));
    }
}

// =====================================================================
//   Env: the real sky. Where is the player (IP address -> city, latitude, longitude) and what is the weather there
//   (Open-Meteo, no key needed)? Looked up once in the background when the game starts, so nothing waits for it.
//   Offline? Then the sky follows the clock of the computer (day / night by the hour, clear weather).
//   Set ENABLED = false to never use the network.
// =====================================================================
final class Env {
    static final boolean ENABLED = true;
    enum Weather { CLEAR, PARTLY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, STORM }

    static volatile boolean done, located, hasWeather;
    static volatile double lat, lon, temp = Double.NaN, wind;
    static volatile int code = -1, cloud;
    static volatile String city = "", region = "", country = "";

    static void start() {
        if (!ENABLED) { done = true; return; }
        Thread t = new Thread(Env::lookup, "env-lookup");
        t.setDaemon(true);
        t.start();
    }

    static void lookup() {
        try {
            java.net.http.HttpClient http = java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(3)).build();
            String j = get(http, "https://ipapi.co/json/");
            if (j != null && !Double.isNaN(num(j, "latitude")) && !j.contains("\"error\"")) {
                lat = num(j, "latitude"); lon = num(j, "longitude");
                city = clean(str(j, "city")); region = clean(str(j, "region")); country = clean(str(j, "country_name"));
                located = true;
            } else {
                j = get(http, "http://ip-api.com/json/?fields=status,country,regionName,city,lat,lon");
                if (j != null && j.contains("\"success\"") && !Double.isNaN(num(j, "lat"))) {
                    lat = num(j, "lat"); lon = num(j, "lon");
                    city = clean(str(j, "city")); region = clean(str(j, "regionName")); country = clean(str(j, "country"));
                    located = true;
                }
            }
            if (located) {
                String w = get(http, "https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon
                        + "&current=temperature_2m,weather_code,cloud_cover,wind_speed_10m&wind_speed_unit=ms");
                int i = w == null ? -1 : w.indexOf("\"current\":{");
                if (i >= 0) {
                    String c = w.substring(i);
                    double t = num(c, "temperature_2m"), wc = num(c, "weather_code"), cc = num(c, "cloud_cover"), ws = num(c, "wind_speed_10m");
                    if (!Double.isNaN(t) && !Double.isNaN(wc)) {
                        temp = t; code = (int) wc; cloud = Double.isNaN(cc) ? 0 : (int) cc; wind = Double.isNaN(ws) ? 0 : ws;
                        hasWeather = true;
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            done = true;
        }
    }

    static String get(java.net.http.HttpClient http, String url) {
        try {
            java.net.http.HttpRequest rq = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url))
                    .timeout(java.time.Duration.ofSeconds(4)).header("User-Agent", "TheGardenGame/1.0").GET().build();
            java.net.http.HttpResponse<String> rs = http.send(rq, java.net.http.HttpResponse.BodyHandlers.ofString());
            return rs.statusCode() == 200 ? rs.body() : null;
        } catch (Exception e) {
            return null;
        }
    }

    static double num(String json, String key) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)").matcher(json);
        return m.find() ? Double.parseDouble(m.group(1)) : Double.NaN;
    }

    static String str(String json, String key) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return m.find() ? m.group(1) : "";
    }

    /** Capital ASCII letters only: the pixel font has no accents. */
    static String clean(String s) {
        String n = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replaceAll("[^A-Za-z0-9 .,'-]", "").trim().toUpperCase(Locale.ENGLISH);
    }

    static String placeText() {
        StringBuilder b = new StringBuilder();
        for (String p : new String[]{city, region, country}) {
            if (p.isEmpty() || b.toString().contains(p)) continue;
            if (b.length() > 0) b.append(", ");
            b.append(p);
        }
        String s = b.toString();
        return s.length() > 52 ? s.substring(0, 52) : s;
    }

    /** The time zone of the computer, e.g. "ASIA / KUALA LUMPUR" (used when the place cannot be found). */
    static String zoneText() { return ZoneId.systemDefault().getId().replace("_", " ").replace("/", " / ").toUpperCase(Locale.ENGLISH); }

    static Weather weather() {
        if (!hasWeather) return Weather.CLEAR;
        int c = code;
        if (c == 0) return Weather.CLEAR;
        if (c <= 2) return Weather.PARTLY;
        if (c == 3) return Weather.CLOUDY;
        if (c == 45 || c == 48) return Weather.FOG;
        if (c >= 51 && c <= 57) return Weather.DRIZZLE;
        if ((c >= 61 && c <= 67) || (c >= 80 && c <= 82)) return Weather.RAIN;
        if ((c >= 71 && c <= 77) || c == 85 || c == 86) return Weather.SNOW;
        if (c >= 95) return Weather.STORM;
        return Weather.CLOUDY;
    }

    static String weatherName() {
        switch (weather()) {
            case CLEAR: return "CLEAR SKY";
            case PARTLY: return "PARTLY CLOUDY";
            case CLOUDY: return "OVERCAST";
            case FOG: return "FOG";
            case DRIZZLE: return "DRIZZLE";
            case RAIN: return "RAIN";
            case SNOW: return "SNOW";
            default: return "THUNDERSTORM";
        }
    }

    static String weatherLine() {
        return weatherName() + "   " + Math.round(temp) + "C   WIND " + Math.round(wind * 3.6) + " KMH";
    }

    /** What the sky looks like right now (sun height, moon phase, weather). */
    static final class Sky {
        double elev;            // sun height above the horizon in degrees (negative = below)
        double ha;              // sun hour angle in radians (0 = noon, negative = morning)
        double moonPhase;       // 0 = new moon, 0.5 = full moon
        Weather weather = Weather.CLEAR;
        double cloud, wind, temp = Double.NaN;
        String place = "", text = "";

        double gloom() {
            double w = 0;
            switch (weather) {
                case PARTLY: w = 0.08; break;
                case CLOUDY: w = 0.55; break;
                case FOG: w = 0.45; break;
                case DRIZZLE: w = 0.5; break;
                case RAIN: w = 0.75; break;
                case SNOW: w = 0.35; break;
                case STORM: w = 1.0; break;
                default: w = 0;
            }
            return Math.min(1, w + cloud * 0.2);
        }
    }

    static Sky sky() {
        Sky s = new Sky();
        LocalDateTime now = LocalDateTime.now();
        double hour = now.getHour() + now.getMinute() / 60.0 + now.getSecond() / 3600.0;
        if (located) {                                                   // real sun position from latitude, longitude and UTC time
            java.time.ZonedDateTime u = java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC);
            double hu = u.getHour() + u.getMinute() / 60.0 + u.getSecond() / 3600.0;
            double gm = 2 * Math.PI / 365 * (u.getDayOfYear() - 1 + (hu - 12) / 24);
            double eq = 229.18 * (0.000075 + 0.001868 * Math.cos(gm) - 0.032077 * Math.sin(gm) - 0.014615 * Math.cos(2 * gm) - 0.040849 * Math.sin(2 * gm));
            double decl = 0.006918 - 0.399912 * Math.cos(gm) + 0.070257 * Math.sin(gm) - 0.006758 * Math.cos(2 * gm)
                    + 0.000907 * Math.sin(2 * gm) - 0.002697 * Math.cos(3 * gm) + 0.00148 * Math.sin(3 * gm);
            double ha = Math.toRadians((hu * 60 + eq + 4 * lon) / 4 - 180), la = Math.toRadians(lat);
            double cz = Math.sin(la) * Math.sin(decl) + Math.cos(la) * Math.cos(decl) * Math.cos(ha);
            s.elev = 90 - Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, cz))));
            s.ha = Math.atan2(Math.sin(ha), Math.cos(ha));
        } else {                                                         // offline: the sun is up from about 6:30 to 17:30
            s.ha = (hour - 12) / 12 * Math.PI;
            s.elev = 62 * Math.cos(s.ha) - 8;
        }
        double days = (java.time.Instant.now().getEpochSecond() - 947182440L) / 86400.0;   // new moon on 6 Jan 2000
        s.moonPhase = ((days % 29.530588853) + 29.530588853) % 29.530588853 / 29.530588853;
        if (hasWeather) {
            s.weather = weather();
            s.cloud = Math.max(0, Math.min(1, cloud / 100.0));
            s.wind = wind;
            s.temp = temp;
        }
        s.place = located ? placeText() : zoneText();
        s.text = hasWeather ? weatherLine() : "CLEAR SKY (NO WEATHER DATA)";
        return s;
    }
}

// =====================================================================
//   Progress: the energy the player has collected in the WHOLE game, from Level 1 until now.
//   Every level writes its own count here; the top-right panel and the speed of the trucks
//   in Level 3 read the total. [0] = Level 1 maze, [1] = Level 2 cards, [2] = Level 3 trucks.
// =====================================================================
final class Progress {
    static final int[] got = new int[3], total = new int[3];

    /** A new run starts (Level 1): everything back to zero. Level 1's total is set when its maze is built. */
    static void reset() {
        java.util.Arrays.fill(got, 0);
        total[0] = 0;
        total[1] = Level2.energyCards();
        total[2] = Level3.ENERGY.length;
    }

    static int gotAll() { return got[0] + got[1] + got[2]; }
    static int totalAll() { return total[0] + total[1] + total[2]; }
    static int pct() { int t = totalAll(); return t == 0 ? 0 : (int) Math.round(100.0 * gotAll() / t); }

    /** More than half of ALL the energy: the trucks of Level 3 drive twice as fast (also right when Level 3 starts). */
    static boolean boosted() { return gotAll() * 2 > totalAll(); }
}

// =====================================================================
//   Hud: the status bars of the canvas levels (Level 1 and 2).
//   Top-left = the two missions of this level, top-right = total energy of the whole game.
//   (Level 3 builds the same two blocks with nodes.)
// =====================================================================
final class Hud {
    // sci-fi palette: dark glass, cyan neon, green "done"
    static final Color TEXT = Color.web("#D6F6FF"), NEON = Color.web("#27E0FF"), BRIGHT = Color.web("#9BF3FF"),
            DONE = Color.web("#7CFFB2"), DIM = Color.web("#A9DFF0");
    static final double PW = 460, PH = 52;       // the two frames (missions / total energy) of Level 1 and 2 have the same size

    /** A game-style HUD frame: dark glass with cut corners, neon edge, scan lines, bright corner brackets and a blinking LED. */
    static void techPanel(GraphicsContext g, double x, double y, double w, double h) {
        double c = Math.min(12, h / 4);
        double[] xs = {x + c, x + w - c, x + w, x + w, x + w - c, x + c, x, x};
        double[] ys = {y, y, y + c, y + h - c, y + h, y + h, y + h - c, y + c};
        g.setStroke(Color.rgb(39, 224, 255, 0.18));                    // soft glow
        g.setLineWidth(7);
        g.strokePolygon(xs, ys, 8);
        g.setFill(Color.rgb(8, 20, 40, 0.86));                         // glass
        g.fillPolygon(xs, ys, 8);
        g.setStroke(Color.rgb(39, 224, 255, 0.08));                    // scan lines
        g.setLineWidth(1);
        for (double yy = y + 5; yy < y + h - 3; yy += 4) g.strokeLine(x + 6, yy, x + w - 6, yy);
        g.setStroke(NEON);                                             // edge
        g.setLineWidth(2);
        g.strokePolygon(xs, ys, 8);
        g.setStroke(BRIGHT);                                           // bright brackets: top-left and bottom-right
        g.setLineWidth(3);
        g.strokeLine(x, y + c + 10, x, y + c);
        g.strokeLine(x, y + c, x + c, y);
        g.strokeLine(x + c, y, x + c + 16, y);
        g.strokeLine(x + w, y + h - c - 10, x + w, y + h - c);
        g.strokeLine(x + w, y + h - c, x + w - c, y + h);
        g.strokeLine(x + w - c, y + h, x + w - c - 16, y + h);
        boolean on = (System.nanoTime() / 450_000_000L) % 2 == 0;      // status LED
        g.setFill(on ? Color.web("#5CFF9D") : Color.web("#2B7A55"));
        g.fillOval(x + w - 20, y + 7, 6, 6);
    }

    /** A small check box; ticked (green) when the mission is done. */
    static void box(GraphicsContext g, double x, double y, boolean done, Color edge) {
        g.setFill(done ? Color.web("#1F9E63") : Color.rgb(0, 0, 0, 0.35));
        g.fillRect(x, y, 14, 14);
        g.setStroke(done ? DONE : edge);
        g.setLineWidth(2);
        g.strokeRect(x, y, 14, 14);
        if (done) {
            g.setStroke(Color.WHITE);
            g.setLineWidth(3);
            g.strokeLine(x + 3, y + 7, x + 6, y + 10);
            g.strokeLine(x + 6, y + 10, x + 11, y + 3);
        }
    }

    /** One mission line (check box + text) with its middle at cx. The pixel font is 12 px wide per letter. */
    static void missionLine(GraphicsContext g, double cx, double y, boolean done, String text) {
        double w = 24 + text.length() * 12, x0 = cx - w / 2;
        g.setTextAlign(TextAlignment.LEFT);
        g.setFont(Dialogue.font(12));
        box(g, x0, y - 12, done, NEON);
        g.setFill(done ? DONE : TEXT);
        g.fillText(text, x0 + 24, y);
    }

    /** Top-left frame (460 x 52): the two missions of the level, centred. (x, y) = its top-left corner. */
    static void missionPanel(GraphicsContext g, double x, double y, int got, int total, boolean key) {
        techPanel(g, x, y, PW, PH);
        missionLine(g, x + PW / 2, y + 22, total > 0 && got >= total, "MISSION 1: COLLECT ENERGY " + got + "/" + total);
        missionLine(g, x + PW / 2, y + 44, key, "MISSION 2: FIND THE KEY");
    }

    /** Top-right frame (same size): total energy of the whole game, the percentage and count on top, the bar below, centred. */
    static void totalPanel(GraphicsContext g, double x, double y) {
        techPanel(g, x, y, PW, PH);
        g.setTextAlign(TextAlignment.CENTER);
        g.setFont(Dialogue.font(12));
        g.setFill(Color.web("#7DEBFF"));
        g.fillText("TOTAL ENERGY " + Progress.pct() + "%    " + Progress.gotAll() + "/" + Progress.totalAll(), x + PW / 2, y + 22);
        bar(g, x + (PW - 300) / 2, y + 30, 300, 12);
        g.setTextAlign(TextAlignment.LEFT);
    }

    /** Level 1: the same two frames inside the 60 px blue header (missions on the left). */
    static void stripLeft(GraphicsContext g, int got, int total, boolean key) { missionPanel(g, 8, 4, got, total, key); }

    /** Level 1: total energy frame on the right. */
    static void stripRight(GraphicsContext g, double right) { totalPanel(g, right - PW, 4); }

    /** Segmented neon bar (20 segments) showing Progress.pct(). */
    static void bar(GraphicsContext g, double x, double y, double w, double h) {
        int n = 20;
        double gap = 2, sw = (w - (n - 1) * gap) / n;
        int lit = (int) Math.floor(n * Progress.pct() / 100.0 + 0.0001);
        for (int i = 0; i < n; i++) {
            g.setFill(i < lit ? Color.web("#35E0FF") : Color.web("#12304A"));
            g.fillRect(x + i * (sw + gap), y, sw, h);
        }
        g.setStroke(Color.rgb(39, 224, 255, 0.5));
        g.setLineWidth(1);
        g.strokeRect(x - 2, y - 2, w + 4, h + 4);
    }
}

// =====================================================================
//   Flash: the transition to the next level.
//   Phase 1 (burst):    light pours out of the door - glow, rotating rays, tech rings, sparks - until the screen is white.
//   Phase 2 (dissolve): the next level is already under the light; the white slowly fades away into
//                       scan lines, falling light streaks, rings and sparks.
//   Everything is drawn on one transparent canvas laid over the game.
// =====================================================================
final class Flash {
    static final double BURST = 1.3, FADE = 2.0;       // seconds of phase 1 and 2

    static double ease(double k) { k = Math.max(0, Math.min(1, k)); return k * k * (3 - 2 * k); }

    /** Phase 1, t = 0 .. BURST: the door lights up and the light floods the whole screen. */
    static void burst(GraphicsContext g, double x, double y, double t) {
        double k = Math.min(1, t / BURST), e = k * k;
        g.clearRect(0, 0, W, H);
        glow(g, x, y, 40 + e * 1700, 1);
        rays(g, x, y, t, 150 + e * 1900, 0.55 * Math.min(1, k * 3));
        rings(g, x, y, t, 1);
        sparks(g, x, y, t, 1);
        double w = ease((k - 0.55) / 0.45);                // the last half: everything turns white
        if (w > 0) { g.setFill(Color.rgb(255, 255, 255, w)); g.fillRect(0, 0, W, H); }
    }

    /** Phase 2, t = 0 .. FADE: the white slowly dissolves and the next level appears. */
    static void dissolve(GraphicsContext g, double x, double y, double t) {
        double u = Math.min(1, t / FADE), a = 1 - u;
        g.clearRect(0, 0, W, H);
        g.setFill(Color.rgb(255, 255, 255, Math.pow(a, 1.8)));
        g.fillRect(0, 0, W, H);
        glow(g, x, y, 80 + 900 * a, 0.6 * a);
        rays(g, x, y, t + BURST, 300 + 1500 * a, 0.35 * a);
        rings(g, x, y, t + BURST, a);
        sparks(g, x, y, t + BURST, a);
        g.setStroke(Color.rgb(160, 240, 255, 0.10 * a));      // scan lines
        g.setLineWidth(1);
        for (double yy = 0; yy < H; yy += 4) g.strokeLine(0, yy, W, yy);
        Random r = new Random(13);                            // falling light streaks
        g.setLineWidth(2);
        for (int i = 0; i < 30; i++) {
            double sx = r.nextDouble() * W, len = 80 + r.nextDouble() * 180, sp = 200 + r.nextDouble() * 500;
            double sy = (r.nextDouble() * (H + 300) + t * sp) % (H + 300) - 150;
            g.setStroke(Color.rgb(155, 243, 255, 0.55 * a));
            g.strokeLine(sx, sy, sx, sy + len);
        }
    }

    /** Soft light ball: white in the middle, cyan at the edge, then transparent. */
    static void glow(GraphicsContext g, double x, double y, double r, double alpha) {
        g.setFill(new RadialGradient(0, 0, x, y, r, false, CycleMethod.NO_CYCLE,
                new Stop(0, Color.rgb(255, 255, 255, 0.98 * alpha)),
                new Stop(0.30, Color.rgb(225, 250, 255, 0.80 * alpha)),
                new Stop(0.65, Color.rgb(120, 225, 255, 0.35 * alpha)),
                new Stop(1, Color.rgb(39, 224, 255, 0))));
        g.fillOval(x - r, y - r, 2 * r, 2 * r);
    }

    /** Thin beams of light that turn slowly around the door. */
    static void rays(GraphicsContext g, double x, double y, double t, double len, double alpha) {
        int n = 28;
        for (int i = 0; i < n; i++) {
            double ang = i * 2 * Math.PI / n + t * 0.35 * (i % 2 == 0 ? 1 : -1);
            double wd = 0.03 + 0.02 * ((i * 7) % 3);
            g.setFill(i % 3 == 0 ? Color.rgb(255, 255, 255, alpha) : Color.rgb(150, 235, 255, alpha * 0.8));
            g.fillPolygon(new double[]{x, x + Math.cos(ang - wd) * len, x + Math.cos(ang + wd) * len},
                    new double[]{y, y + Math.sin(ang - wd) * len, y + Math.sin(ang + wd) * len}, 3);
        }
    }

    /** Expanding tech rings: solid circles, dashed circles and a hexagon. */
    static void rings(GraphicsContext g, double x, double y, double t, double a) {
        for (int i = 0; i < 4; i++) {
            double rr = (t * 650 + i * 260) % 1100, al = a * (1 - rr / 1100) * 0.9;
            g.setStroke(Color.rgb(155, 243, 255, al));
            g.setLineWidth(i % 2 == 0 ? 4 : 2);
            if (i % 2 == 0) g.strokeOval(x - rr, y - rr, 2 * rr, 2 * rr);
            else for (int s = 0; s < 24; s++) g.strokeArc(x - rr, y - rr, 2 * rr, 2 * rr, s * 15 + t * 40, 9, ArcType.OPEN);
        }
        double hr = (t * 420) % 900;                       // hexagon
        double[] hx = new double[6], hy = new double[6];
        for (int i = 0; i < 6; i++) { hx[i] = x + Math.cos(i * Math.PI / 3 + t * 0.4) * hr; hy[i] = y + Math.sin(i * Math.PI / 3 + t * 0.4) * hr; }
        g.setStroke(Color.rgb(255, 255, 255, a * (1 - hr / 900) * 0.8));
        g.setLineWidth(3);
        g.strokePolygon(hx, hy, 6);
    }

    /** Little square sparks flying away from the door. */
    static void sparks(GraphicsContext g, double x, double y, double t, double a) {
        Random r = new Random(7);
        for (int i = 0; i < 70; i++) {
            double ang = r.nextDouble() * Math.PI * 2, sp = 200 + r.nextDouble() * 900, life = r.nextDouble();
            double d = (t * sp * 0.8 + life * 200) % 1500;
            double al = a * Math.max(0, 1 - d / 1500), sz = 3 + r.nextDouble() * 5;
            g.setFill(Color.rgb(255, 255, 255, al));
            g.fillRect(x + Math.cos(ang) * d - sz / 2, y + Math.sin(ang) * d - sz / 2, sz, sz);
        }
    }
}
