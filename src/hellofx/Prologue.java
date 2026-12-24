package hellofx;

import javafx.animation.AnimationTimer;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.ArcType;
import javafx.scene.text.TextAlignment;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Random;
import static hellofx.Main.H;
import static hellofx.Main.W;

// =====================================================================
//   PROLOGUE - runs once, after START GAME
//   CLOCK    black screen with the real local date, time, place and weather
//   ROAD     the street on the way home: its sky, sun / moon, weather and light are the REAL ones (see Env)
//   GLITCH   the street tears apart and changes colour
//   TALK1    the player's first reaction (dialogue over the glitch)
//   REVEAL   the glitch turns into the dream garden, three people pop in
//   TALK2    Leo, Clara and Max explain the game and the rules (dialogue)
//   CUT      the player starts to ask something - the game forces the start (black screen)
//   SPACE / ENTER / click = continue,  ESC = skip the current dialogue.
// =====================================================================
class Prologue implements Level {
    static final int W = 1280, H = 720;
    static final double GROUND = 515;                  // feet of the people (y)
    static final double ROAD_FROM = 80, ROAD_TO = 600; // where the player walks on the road (x of the left edge)
    static final double SC = 6;                        // size of one pixel block of a person
    static final double PLAYER_X = 900;                // the player stands on the right in the garden, the three on the left

    enum Beat { CLOCK, ROAD, GLITCH, TALK1, REVEAL, TALK2, CUT }
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH);
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    static final Image GARDEN_BG = Assets.image("bg_fake.png", false);

    // sky colours by the height of the sun: night, blue hour, sunset, golden hour, day
    static final double[] SKY_E = {-12, -6, -1, 6, 20};
    static final Color[] SKY_TOP = {Color.web("#070B1F"), Color.web("#1B2556"), Color.web("#2E3F7C"), Color.web("#4C7FD0"), Color.web("#3E8FEA")};
    static final Color[] SKY_BOT = {Color.web("#1D2B5E"), Color.web("#6A4F8F"), Color.web("#F28B5B"), Color.web("#FFC98A"), Color.web("#BFE4FF")};

    final Runnable onDone;
    final Canvas canvas = new Canvas(W, H);
    final Canvas off = new Canvas(W, H);               // used only to take snapshots of the two scenes
    final StackPane view = new StackPane(canvas);
    final Random rnd = new Random();
    AnimationTimer timer;
    boolean done;
    Env.Sky sky = Env.sky();
    double clockFade = -1;                             // when the clock screen starts to fade out

    Beat beat = Beat.CLOCK;
    double bt, time;                                   // seconds in this beat / since the start
    Dialogue dlg;                                      // the dialogue of TALK1 / TALK2
    WritableImage roadSnap, gardenSnap;

    Prologue(Runnable onDone) {
        this.onDone = onDone;
        view.setMinSize(W, H); view.setPrefSize(W, H); view.setMaxSize(W, H);
        canvas.setOnMousePressed(e -> advance(true));
    }

    @Override public Node view() { return view; }

    @Override public void begin() {
        timer = new AnimationTimer() {
            long last;
            @Override public void handle(long now) {
                if (last == 0) { last = now; return; }
                double dt = Math.min((now - last) / 1e9, 0.05);
                last = now;
                bt += dt;
                time += dt;
                update();
                draw();
            }
        };
        timer.start();
    }

    @Override public void end() { if (timer != null) timer.stop(); }

    // ---------- input ----------
    @Override public void keyPressed(KeyEvent e) {
        KeyCode k = e.getCode();
        if (dlg != null && dlg.keyPressed(k)) return;
        if (k == KeyCode.ENTER || k == KeyCode.SPACE) advance(false);
    }

    @Override public void keyReleased(KeyEvent e) { if (dlg != null) dlg.keyReleased(e.getCode()); }

    /** Mouse click (or Enter / Space): next dialogue page, or skip the clock screen. */
    void advance(boolean mouse) {
        if (dlg != null && dlg.open && (beat == Beat.TALK1 || beat == Beat.TALK2)) { if (mouse) { Sfx.click(); dlg.next(); } return; }
        if (beat == Beat.CLOCK && bt > 0.6 && clockFade < 0) clockFade = bt;
    }

    // ---------- timeline ----------
    void go(Beat b) {
        beat = b;
        bt = 0;
        switch (b) {
            case ROAD:
                sky = Env.sky();                       // the real sky, at this moment
                break;
            case GLITCH:                               // freeze the street: the glitch tears this picture apart
                roadSnap = snap(g -> drawRoad(g, time, ROAD_TO, false, false));
                break;
            case TALK1:
                dlg = Script.prologueShock();
                break;
            case REVEAL:                               // the garden (without people) that the glitch turns into
                gardenSnap = snap(g -> drawGarden(g, time));
                break;
            case TALK2:
                dlg = Script.prologueTalk();
                break;
            default:
                break;
        }
    }

    void update() {
        switch (beat) {
            case CLOCK:
                if (clockFade < 0 && bt > 7.2 && (Env.done || bt > 10)) clockFade = bt;       // wait a little for the place and weather
                if (clockFade >= 0 && bt - clockFade >= 0.8) go(Beat.ROAD);
                break;
            case ROAD:   if (bt > 5.5) go(Beat.GLITCH); break;
            case GLITCH: if (bt > 3) go(Beat.TALK1); break;
            case TALK1:  if (!dlg.open) go(Beat.REVEAL); break;
            case REVEAL: if (bt > 3.8) go(Beat.TALK2); break;
            case TALK2:  if (!dlg.open) go(Beat.CUT); break;
            case CUT:    if (bt > 2.4 && !done) { done = true; onDone.run(); } break;
        }
    }

    WritableImage snap(java.util.function.Consumer<GraphicsContext> paint) {
        paint.accept(off.getGraphicsContext2D());
        return off.snapshot(null, null);
    }

    // ---------- drawing ----------
    void draw() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.setImageSmoothing(false);
        g.setTextAlign(TextAlignment.LEFT);
        switch (beat) {
            case CLOCK:
                drawClock(g);
                break;
            case ROAD: {
                double k = Math.min(1, bt / 5.5);
                double x = ROAD_FROM + (ROAD_TO - ROAD_FROM) * (k * k * (3 - 2 * k));   // eases in and out
                drawRoad(g, time, x, k < 0.96, true);
                drawBanner(g, Math.min(1, bt / 0.8));
                break;
            }
            case GLITCH:
            case TALK1:
                glitch(g, roadSnap, beat == Beat.GLITCH ? Math.min(1, bt / 2.4) : 1);
                if (beat == Beat.TALK1 || bt > 0.4) drawShock(g, ROAD_TO + 8 * SC, GROUND - 22 * SC - 20,
                        beat == Beat.TALK1 ? 1 : Math.min(1, (bt - 0.4) / 0.25));
                break;
            case REVEAL:
                if (bt < 1.6) reveal(g, bt / 1.6);
                else drawGarden(g, time);
                if (bt >= 1.6) drawPeople(g, bt - 1.8, null);
                break;
            case TALK2:
                drawGarden(g, time);
                drawPeople(g, 99, dlg.open ? dlg.who() : null);
                break;
            case CUT:
                if (bt < 1.5) {
                    drawGarden(g, time);
                    drawPeople(g, 99, null);
                    drawBubble(g, PLAYER_X + 8 * SC, GROUND - 22 * SC - 14, "...");   // the player wants to ask something
                } else {
                    g.setFill(Color.BLACK);
                    g.fillRect(0, 0, W, H);                                      // forced start: instant black screen
                }
                break;
        }
        if (dlg != null && (beat == Beat.TALK1 || beat == Beat.TALK2)) dlg.draw(g);

        // fade in from black at the start of the clock and the road, fade the clock out
        double fade = beat == Beat.CLOCK ? 1 - Math.min(1, bt / 0.8) : beat == Beat.ROAD ? 1 - Math.min(1, bt / 0.9) : 0;
        if (fade > 0) { g.setFill(Color.rgb(0, 0, 0, fade)); g.fillRect(0, 0, W, H); }
        if (beat == Beat.CLOCK && clockFade >= 0) { g.setFill(Color.rgb(0, 0, 0, Math.min(1, (bt - clockFade) / 0.8))); g.fillRect(0, 0, W, H); }
    }

    /** The black screen with the real date and time of this computer, and the place and weather found for it. */
    void drawClock(GraphicsContext g) {
        g.setFill(Color.BLACK);
        g.fillRect(0, 0, W, H);
        g.setStroke(Color.web("#1B2A52"));
        g.setLineWidth(3);
        g.strokeRoundRect(90, 70, W - 180, H - 140, 28, 28);

        LocalDateTime now = LocalDateTime.now();
        g.setTextAlign(TextAlignment.CENTER);
        g.setFont(Dialogue.font(16));
        g.setFill(Color.web("#5EEAD4"));
        g.fillText("SYSTEM TIME", W / 2.0, 200);
        g.setFont(Dialogue.font(32));
        g.setFill(Color.web("#A5B4D4"));
        g.fillText(now.format(DATE).toUpperCase(Locale.ENGLISH), W / 2.0, 285);
        g.setFont(Dialogue.font(88));
        g.setFill(Color.WHITE);
        g.fillText(now.format(TIME), W / 2.0, 400);
        g.setFont(Dialogue.font(12));
        g.setFill(Color.web("#6B7AA8"));
        g.fillText("LOCAL TIME  -  " + ZoneId.systemDefault(), W / 2.0, 450);

        boolean blink = (int) (time * 2) % 2 == 0;                       // place and weather (looked up in the background)
        g.setFont(Dialogue.font(18));
        g.setFill(Color.web("#7DEBFF"));
        g.fillText(Env.located ? Env.placeText() : Env.done ? Env.zoneText() : blink ? "LOCATING..." : "", W / 2.0, 530);
        g.setFont(Dialogue.font(14));
        g.setFill(Color.web("#A9DFF0"));
        g.fillText(Env.hasWeather ? Env.weatherLine() : Env.done ? "WEATHER UNAVAILABLE - THE SKY FOLLOWS THE CLOCK" : blink ? "READING THE SKY..." : "", W / 2.0, 566);
        if (bt > 0.6 && blink) {
            g.setFont(Dialogue.font(14));
            g.setFill(Color.web("#FFD34D"));
            g.fillText("PRESS ENTER OR CLICK", W / 2.0, 640);
        }
        g.setTextAlign(TextAlignment.LEFT);
    }

    /** Game-style banner at the top-left of the road: place, temperature and weather. */
    void drawBanner(GraphicsContext g, double a) {
        g.save();
        g.setGlobalAlpha(a);
        Hud.techPanel(g, 24, 22, 470, 62);
        g.setTextAlign(TextAlignment.LEFT);
        g.setFont(Dialogue.font(12));
        g.setFill(Color.web("#D6F6FF"));
        g.fillText(sky.place, 44, 48);
        g.setFill(Color.web("#7DEBFF"));
        g.fillText(sky.text.length() > 36 ? sky.text.substring(0, 36) : sky.text, 44, 70);
        g.restore();
    }

    // ----- the street: sky, sun, moon, clouds, weather and light follow the real time, place and weather -----
    static double clamp(double v) { return Math.max(0, Math.min(1, v)); }

    static Color mix(Color a, Color b, double k) {
        k = clamp(k);
        return Color.color(a.getRed() + (b.getRed() - a.getRed()) * k, a.getGreen() + (b.getGreen() - a.getGreen()) * k,
                a.getBlue() + (b.getBlue() - a.getBlue()) * k, a.getOpacity() + (b.getOpacity() - a.getOpacity()) * k);
    }

    static Color skyAt(Color[] c, double e) {
        if (e <= SKY_E[0]) return c[0];
        for (int i = 1; i < SKY_E.length; i++)
            if (e <= SKY_E[i]) return mix(c[i - 1], c[i], (e - SKY_E[i - 1]) / (SKY_E[i] - SKY_E[i - 1]));
        return c[c.length - 1];
    }

    void drawRoad(GraphicsContext g, double t, double playerX, boolean walking, boolean phone) {
        Env.Sky s = sky;
        double e = s.elev, nightF = clamp((-e - 2) / 8), dayF = clamp((e + 2) / 14), cover = s.cloud, gloom = s.gloom();
        g.setFill(new LinearGradient(0, 0, 0, 470, false, CycleMethod.NO_CYCLE,
                new Stop(0, skyAt(SKY_TOP, e)), new Stop(1, skyAt(SKY_BOT, e))));
        g.fillRect(0, 0, W, H);

        if (nightF > 0) {                                            // twinkling stars (hidden by clouds)
            Random r = new Random(11);
            for (int i = 0; i < 70; i++) {
                double sx = r.nextDouble() * W, sy = r.nextDouble() * 300;
                g.setFill(Color.rgb(255, 255, 255, nightF * (1 - 0.85 * cover) * (0.4 + 0.6 * Math.abs(Math.sin(t * 2 + i)))));
                g.fillRect(sx, sy, i % 3 == 0 ? 3 : 2, 2);
            }
        }
        if (e > -4) {                                                // the sun
            double sx = W * (0.5 + 0.46 * Math.sin(s.ha)), sy = Math.max(60, 470 - e * 5.0);
            double a = (1 - 0.75 * cover) * clamp((e + 4) / 6);
            Color warm = mix(Color.web("#FF8A3D"), Color.web("#FFF3A0"), e / 25);
            g.setFill(new RadialGradient(0, 0, sx, sy, 170, false, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.color(warm.getRed(), warm.getGreen(), warm.getBlue(), 0.55 * a)), new Stop(1, Color.color(1, 0.8, 0.5, 0))));
            g.fillOval(sx - 170, sy - 170, 340, 340);
            g.setFill(Color.color(warm.getRed(), warm.getGreen(), warm.getBlue(), a));
            g.fillOval(sx - 36, sy - 36, 72, 72);
        }
        double mHa = s.ha + 2 * Math.PI * s.moonPhase, mE = 55 * Math.cos(mHa) - 5;          // the moon, with its real phase
        double moonA = clamp((8 - e) / 12) * (1 - 0.8 * cover);
        if (mE > -3 && moonA > 0.02) moon(g, W * (0.5 + 0.46 * Math.sin(mHa)), Math.max(50, 470 - mE * 5.0), 34, s.moonPhase, moonA);

        int clouds = (int) Math.round(cover * 8) + (gloom > 0.3 ? 2 : 0);          // clouds
        Color cc = mix(mix(Color.web("#3A4470"), Color.web("#F2F6FB"), dayF), Color.web("#6B7487"), gloom * dayF);
        for (int i = 0; i < clouds; i++)
            cloudAt(g, ((i * 233 + t * (6 + i % 3 * 3)) % (W + 400)) - 200, 40 + (i * 71) % 260, 0.9 + (i % 3) * 0.35, cc);

        Random r = new Random(5);                                    // city skyline, windows light up at night
        Color bld = mix(Color.web("#10183A"), Color.web("#73849E"), dayF);
        for (double x = 0; x < W; ) {
            double bw = 70 + r.nextInt(90), bh = 140 + r.nextInt(190);
            g.setFill(bld);
            g.fillRect(x, 470 - bh, bw, bh);
            for (double wy = 470 - bh + 14; wy < 450; wy += 26)
                for (double wx = x + 10; wx < x + bw - 14; wx += 22)
                    if (r.nextInt(100) < 45) { g.setFill(Color.rgb(255, 217, 138, 0.75 * nightF + 0.10 * (1 - nightF))); g.fillRect(wx, wy, 10, 14); }
            x += bw + 6;
        }

        g.setFill(mix(Color.web("#2B3358"), Color.web("#9AA1B4"), dayF));         // pavement and road
        g.fillRect(0, 470, W, 110);
        g.setFill(mix(Color.web("#3A4470"), Color.web("#B7BDCC"), dayF));
        g.fillRect(0, 470, W, 8);
        g.setFill(mix(Color.web("#14182E"), Color.web("#5A5F73"), dayF));
        g.fillRect(0, 580, W, 140);
        g.setFill(Color.rgb(255, 211, 77, 0.8));
        for (double dx = 20; dx < W; dx += 120) g.fillRect(dx, 648, 70, 6);

        for (double lx : new double[]{170, 560, 950, 1300}) {        // street lamps: light only when it is dark
            g.setFill(Color.rgb(255, 226, 140, 0.10 * (1 - dayF)));
            g.fillPolygon(new double[]{lx - 12, lx + 12, lx + 150, lx - 150}, new double[]{318, 318, 574, 574}, 4);
            g.setFill(Color.web("#0C1127"));
            g.fillRect(lx - 4, 310, 8, 165);
            g.fillRect(lx - 4, 306, 30, 6);
            g.setFill(Color.rgb(255, 226, 140, 0.20 * (1 - dayF)));
            g.fillOval(lx + 2, 292, 60, 44);
            g.setFill(mix(Color.web("#FFE28C"), Color.web("#9AA1B4"), dayF));
            g.fillRect(lx + 16, 310, 16, 8);
        }

        double bob = walking ? Math.abs(Math.sin(t * 8)) * 3 : 0;      // the player walks to the right looking at the glowing phone
        double top = GROUND - 22 * SC - bob;
        g.setFill(Color.rgb(0, 0, 0, 0.25));
        g.fillOval(playerX + 4, GROUND - 6, 16 * SC - 8, 14);
        Cast.person(g, playerX, top, SC, Cast.PLAYER, true, walking && (int) (t * 6) % 2 == 0);
        if (phone) {
            double fx = playerX + 12 * SC + 4, fy = top + 11 * SC;
            g.setFill(Color.rgb(120, 230, 255, 0.22));
            g.fillOval(fx - 26, fy - 22, 76, 80);
            g.setFill(Color.web("#1B1F33"));
            g.fillRoundRect(fx, fy, 20, 32, 4, 4);
            g.setFill(Color.web("#8FF0FF"));
            g.fillRect(fx + 3, fy + 4, 14, 22);
        }
        if (gloom > 0) {                                             // dull light under heavy clouds
            g.setFill(Color.web("#141E32", 0.40 * gloom * (0.35 + 0.65 * dayF)));
            g.fillRect(0, 0, W, H);
        }
        weatherFx(g, t, s);
    }

    void cloudAt(GraphicsContext g, double x, double y, double sc, Color c) {
        g.setFill(Color.color(c.getRed(), c.getGreen(), c.getBlue(), 0.88));
        g.fillRoundRect(x, y + 14 * sc, 110 * sc, 30 * sc, 30 * sc, 30 * sc);
        g.fillOval(x + 14 * sc, y, 50 * sc, 44 * sc);
        g.fillOval(x + 46 * sc, y + 8 * sc, 50 * sc, 36 * sc);
    }

    /** The moon with its real phase: lit half disc plus the curved line between light and dark. */
    void moon(GraphicsContext g, double cx, double cy, double r, double ph, double a) {
        g.setFill(Color.web("#FFF4C8", 0.10 * a));
        g.fillOval(cx - r * 2.2, cy - r * 2.2, r * 4.4, r * 4.4);
        Color dark = Color.web("#2A3358", a), lit = Color.web("#FFF4C8", a);
        g.setFill(dark);
        g.fillOval(cx - r, cy - r, 2 * r, 2 * r);
        g.setFill(lit);
        g.fillArc(cx - r, cy - r, 2 * r, 2 * r, ph < 0.5 ? -90 : 90, 180, ArcType.ROUND);
        double c = Math.cos(2 * Math.PI * ph), rx = Math.abs(c) * r;
        if (rx > 0.5) {
            g.setFill(c > 0 ? dark : lit);
            g.fillOval(cx - rx, cy - r, 2 * rx, 2 * r);
        }
    }

    /** Rain, snow, fog and lightning in front of the street. */
    void weatherFx(GraphicsContext g, double t, Env.Sky s) {
        Env.Weather w = s.weather;
        if (w == Env.Weather.RAIN || w == Env.Weather.DRIZZLE || w == Env.Weather.STORM) {
            double inten = w == Env.Weather.DRIZZLE ? 0.35 : w == Env.Weather.RAIN ? 0.7 : 1.0;
            double slant = Math.min(1.2, s.wind / 10) * 0.5 + 0.12;
            Random r = new Random(77);
            g.setStroke(Color.rgb(190, 215, 255, 0.30 + 0.25 * inten));
            g.setLineWidth(1.5);
            for (int i = 0; i < 80 + 170 * inten; i++) {
                double rx = r.nextDouble() * W, ry = r.nextDouble() * H, len = 14 + r.nextDouble() * 12;
                double y = (ry + t * (700 + 300 * r.nextDouble())) % (H + 40) - 20, x = rx - slant * y;
                g.strokeLine(x, y, x - slant * len, y + len);
            }
        }
        if (w == Env.Weather.SNOW) {
            Random r = new Random(78);
            for (int i = 0; i < 140; i++) {
                double rx = r.nextDouble() * W, ry = r.nextDouble() * H, sp = 40 + r.nextDouble() * 60, sz = 2 + r.nextInt(3);
                g.setFill(Color.rgb(255, 255, 255, 0.85));
                g.fillRect((rx + Math.sin(t * 0.8 + i) * 20 + W) % W, (ry + t * sp) % H, sz, sz);
            }
        }
        if (w == Env.Weather.FOG) {
            g.setFill(new LinearGradient(0, 250, 0, H, false, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.rgb(210, 220, 230, 0)), new Stop(0.6, Color.rgb(210, 220, 230, 0.45)), new Stop(1, Color.rgb(210, 220, 230, 0.55))));
            g.fillRect(0, 250, W, H - 250);
            g.setFill(Color.rgb(210, 220, 230, 0.15));
            g.fillRect(0, 0, W, H);
        }
        if (w == Env.Weather.STORM) {
            double ph = t % 6.0;
            double fl = ph < 0.12 ? 0.55 * (1 - ph / 0.12) : ph > 0.3 && ph < 0.38 ? 0.35 * (1 - (ph - 0.3) / 0.08) : 0;
            if (fl > 0) {
                g.setFill(Color.rgb(255, 255, 255, fl));
                g.fillRect(0, 0, W, H);
                if (ph < 0.12) {                                     // a bolt of lightning
                    Random r = new Random((long) (t / 6));
                    double x = 200 + r.nextDouble() * 800, y = 0;
                    g.setStroke(Color.rgb(255, 255, 255, 0.95));
                    g.setLineWidth(4);
                    while (y < 430) { double nx = x + (r.nextDouble() - 0.5) * 70, ny = y + 40 + r.nextDouble() * 30; g.strokeLine(x, y, nx, ny); x = nx; y = ny; }
                }
            }
        }
    }

    /** "!" above the player's head, pops up with a little bounce. */
    void drawShock(GraphicsContext g, double cx, double y, double k) {
        double s = 1 + 0.35 * Math.sin(Math.min(1, k) * Math.PI);
        g.save();
        g.translate(cx, y);
        g.scale(s, s);
        g.setFill(Color.web("#E5484D"));
        g.fillOval(-26, -52, 52, 52);
        g.setFill(Color.WHITE);
        g.setTextAlign(TextAlignment.CENTER);
        g.setFont(Dialogue.font(40));
        g.fillText("!", 0, -10);
        g.restore();
        g.setTextAlign(TextAlignment.LEFT);
    }

    /** Speech bubble with a short text. */
    void drawBubble(GraphicsContext g, double cx, double y, String s) {
        double w = 40 + s.length() * 18;
        g.setFill(Color.WHITE);
        g.fillRoundRect(cx - w / 2, y - 50, w, 46, 16, 16);
        g.fillPolygon(new double[]{cx - 8, cx + 8, cx}, new double[]{y - 6, y - 6, y + 8}, 3);
        g.setFill(Color.web("#17213F"));
        g.setTextAlign(TextAlignment.CENTER);
        g.setFont(Dialogue.font(24));
        g.fillText(s, cx, y - 16);
        g.setTextAlign(TextAlignment.LEFT);
    }

    // ----- the glitch: the frozen picture is cut into strips that slide sideways, with colour noise -----
    void glitch(GraphicsContext g, Image snap, double k) {
        g.drawImage(snap, 0, 0);
        Random r = new Random((long) (time * 24));                   // a new pattern about 24 times a second
        int n = (int) (6 + 24 * k);
        for (int i = 0; i < n; i++) {
            double sy = r.nextDouble() * H, sh = Math.min(H - sy, 4 + r.nextDouble() * (20 + 70 * k));
            double dx = (r.nextDouble() - 0.5) * 220 * k;
            g.drawImage(snap, 0, sy, W, sh, dx, sy, W, sh);
        }
        int[][] noise = {{0, 255, 255}, {255, 0, 200}, {255, 230, 0}};
        for (int i = 0; i < n / 2; i++) {
            int[] c = noise[i % 3];
            g.setFill(Color.rgb(c[0], c[1], c[2], 0.18 + 0.22 * k));
            g.fillRect(r.nextDouble() * W, r.nextDouble() * H, 40 + r.nextDouble() * 400, 3 + r.nextDouble() * 14);
        }
        if (r.nextInt(100) < 10 + 30 * k) { g.setFill(Color.rgb(255, 0, 120, 0.10)); g.fillRect(0, 0, W, H); }
        g.setFill(Color.rgb(0, 0, 0, 0.12));
        for (double y = 0; y < H; y += 4) g.fillRect(0, y, W, 1);    // scan lines
    }

    /** The glitchy road is replaced by the garden, strip by strip (p = 0..1). */
    void reveal(GraphicsContext g, double p) {
        g.drawImage(gardenSnap, 0, 0);
        int bands = 30;
        double bh = Math.ceil((double) H / bands);
        Random r = new Random(99);
        for (int i = 0; i < bands; i++) {
            double thr = r.nextDouble() * 0.9, y = i * bh, h = Math.min(bh, H - y);
            if (p > thr) continue;                                   // this strip already shows the garden
            g.drawImage(roadSnap, 0, y, W, h, (rnd.nextDouble() - 0.5) * 80, y, W, h);
        }
        g.setFill(Color.rgb(255, 255, 255, 0.35 * Math.max(0, 1 - Math.abs(p - 0.7) / 0.3)));   // white flash
        g.fillRect(0, 0, W, H);
    }

    // ----- the dream garden: the picture of The Garden (the fake, bright one) with glowing dust in front -----
    void drawGarden(GraphicsContext g, double t) {
        g.setImageSmoothing(true);
        if (GARDEN_BG != null) g.drawImage(GARDEN_BG, 0, 0, W, H);
        else { g.setFill(Color.web("#0B2A4D")); g.fillRect(0, 0, W, H); }
        g.setImageSmoothing(false);
        for (int i = 0; i < 26; i++) {                               // floating sparkles
            double sx = (i * 173 + t * 12 * (1 + i % 3)) % W, sy = 120 + (i * 97) % 380 + Math.sin(t * 1.5 + i) * 14, sz = 3 + (i % 3) * 2;
            g.setFill(Color.rgb(125, 249, 230, 0.35 + 0.5 * Math.abs(Math.sin(t * 2 + i))));
            g.fillPolygon(new double[]{sx, sx + sz, sx, sx - sz}, new double[]{sy - sz * 1.6, sy, sy + sz * 1.6, sy}, 4);
        }
        g.setFill(Color.rgb(3, 10, 30, 0.18));                       // a little darker, so the people stand out
        g.fillRect(0, 0, W, H);
    }

    /** easeOutBack: 0 -> 1 with a little overshoot (the "pop" of a character appearing). */
    static double pop(double k) {
        if (k <= 0) return 0;
        if (k >= 1) return 1;
        double c1 = 1.70158, c3 = c1 + 1;
        return 1 + c3 * Math.pow(k - 1, 3) + c1 * Math.pow(k - 1, 2);
    }

    /** One standing person: feet at (centre, GROUND). lift = hop height of whoever is talking. */
    void figure(GraphicsContext g, Cast.Look look, double left, boolean flip, double popScale, double lift) {
        if (popScale <= 0) return;
        double w = 16 * SC, h = 22 * SC;
        g.setFill(Color.rgb(0, 0, 0, 0.30));
        g.fillOval(left + 4, GROUND - 6, w - 8, 14);
        g.save();
        g.translate(left + w / 2, GROUND - lift);
        g.scale(popScale * (flip ? -1 : 1), popScale);
        Cast.person(g, -w / 2, -h, SC, look, true, false);
        g.restore();
    }

    /** Leo, Clara and Max on the left, the player on the right (like the portraits of the dialogue). k = seconds since Leo appeared. */
    void drawPeople(GraphicsContext g, double k, Dialogue.Who talking) {
        double hop = Math.abs(Math.sin(time * 7)) * 6;
        double[] at = {150, 290, 430};
        figure(g, Cast.LEO, at[0], false, pop(k / 0.5), talking == Dialogue.Who.LEO ? hop : 0);
        figure(g, Cast.CLARA, at[1], false, pop((k - 0.4) / 0.5), talking == Dialogue.Who.CLARA ? hop : 0);
        figure(g, Cast.MAX, at[2], false, pop((k - 0.8) / 0.5), talking == Dialogue.Who.MAX ? hop : 0);
        figure(g, Cast.PLAYER, PLAYER_X, true, 1, talking == Dialogue.Who.PLAYER ? hop : 0);
        for (int i = 0; i < 3; i++) {                                // a burst of sparkles when somebody appears
            double age = k - i * 0.4;
            if (age < 0 || age > 0.7) continue;
            double cx = at[i] + 8 * SC, cy = GROUND - 11 * SC, rr = 40 + age * 120;
            g.setFill(Color.rgb(255, 255, 255, 0.8 * (1 - age / 0.7)));
            for (int a = 0; a < 6; a++) {
                double ang = a * Math.PI / 3 + age * 2;
                double sx = cx + Math.cos(ang) * rr, sy = cy + Math.sin(ang) * rr, s = 8 * (1 - age / 0.7) + 2;
                g.fillPolygon(new double[]{sx, sx + s, sx, sx - s}, new double[]{sy - s * 1.6, sy, sy + s * 1.6, sy}, 4);
            }
        }
    }
}
