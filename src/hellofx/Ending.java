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
import javafx.scene.text.TextAlignment;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import static hellofx.Main.H;
import static hellofx.Main.W;

// =====================================================================
//   ENDING - after Level 3. The energy of the whole game decides:
//   50% or more  -> BAD ENDING: the three "people" are puppets, The Garden laughs and its vines grab the player.
//                   Vesper opens a rift in time: REWIND (second run from Level 1) or STAY (ETERNAL PUPPET).
//   less than 50% -> TRUE ENDING: the illusion breaks, The Garden rages and fades, the real, abandoned garden
//                   appears, the player sees the bench under the Ferris wheel and runs away.
//   Mouse / SPACE / ENTER = continue, ESC = skip the current dialogue. (No gore is drawn: only silhouettes.)
// =====================================================================
class Ending implements Level {
    static final int W = 1280, H = 720;
    static final double GROUND = 505, SC = 6, PLAYER_X = 900;
    enum Step { INTRO, TALK1, VESPER_IN, TALK_V, CHOICE, TALK_A1, REWIND, TALK_A2, BLACK_BAD,
                T_DOOR, T_TALK1, T_SHATTER, T_OUT, T_TALK2, T_REVEAL, T_TALK3, T_RUN, T_TITLE }

    static final Image BG_FAKE = Assets.image("bg_fake.png", false), BG_TRUE = Assets.image("bg_true.png", false),
            VESPER = Assets.image("p_vesper_full.png", false), RUN = Assets.image("p_player_run.png", false);

    final boolean bad = Progress.gotAll() * 2 >= Progress.totalAll();     // 50% or more of all the energy
    final Runnable toHome, toLevel1;
    final java.util.List<WritableImage> history;                         // screens of the levels (for the rewind)
    final Canvas canvas = new Canvas(W, H), off = new Canvas(W, H);
    final StackPane view = new StackPane(canvas);
    final Random rnd = new Random();
    AnimationTimer timer;
    Step step;
    Dialogue dlg;
    double st, time, vineGrow;
    int choice;                                                          // 0 = rewind, 1 = stay
    WritableImage snapImg;
    java.util.List<WritableImage> rewindFrames = new ArrayList<>();
    boolean finished;

    Ending(Runnable toHome, Runnable toLevel1, java.util.List<WritableImage> history) {
        this.toHome = toHome; this.toLevel1 = toLevel1; this.history = history;
        view.setMinSize(W, H); view.setPrefSize(W, H); view.setMaxSize(W, H);
        canvas.setOnMousePressed(e -> {
            if (step == Step.CHOICE) { int c = choiceAt(e.getX(), e.getY()); if (c >= 0) { choice = c; confirm(); } }
            else click();
        });
        canvas.setOnMouseMoved(e -> { if (step == Step.CHOICE) { int c = choiceAt(e.getX(), e.getY()); if (c >= 0) choice = c; } });
        go(bad ? Step.INTRO : Step.T_DOOR);
    }

    @Override public Node view() { return view; }

    @Override public void begin() {
        timer = new AnimationTimer() {
            long last;
            @Override public void handle(long now) {
                if (last == 0) { last = now; return; }
                double dt = Math.min((now - last) / 1e9, 0.05);
                last = now;
                st += dt; time += dt;
                update(dt);
                draw();
            }
        };
        timer.start();
    }

    @Override public void end() { if (timer != null) timer.stop(); }

    // ---------- input ----------
    boolean talking() { return dlg != null && dlg.open; }

    @Override public void keyPressed(KeyEvent e) {
        KeyCode k = e.getCode();
        if (dlg != null && dlg.keyPressed(k)) return;
        if (step == Step.CHOICE) {
            if (k == KeyCode.UP || k == KeyCode.W || k == KeyCode.DOWN || k == KeyCode.S) { choice = 1 - choice; Sfx.hover(); }
            else if (k == KeyCode.DIGIT1) { choice = 0; confirm(); }
            else if (k == KeyCode.DIGIT2) { choice = 1; confirm(); }
            else if (k == KeyCode.ENTER || k == KeyCode.SPACE) confirm();
            return;
        }
        if (k == KeyCode.ENTER || k == KeyCode.SPACE) click();
    }

    @Override public void keyReleased(KeyEvent e) { if (dlg != null) dlg.keyReleased(e.getCode()); }

    void click() {
        if (talking()) { Sfx.click(); dlg.next(); return; }
        if ((step == Step.BLACK_BAD || step == Step.T_TITLE) && st > 2.5 && !finished) { finished = true; Sfx.click(); toHome.run(); }
    }

    void confirm() {
        Sfx.click();
        go(choice == 0 ? Step.TALK_A1 : Step.TALK_A2);
    }

    double[] choiceBox(int i) { return new double[]{200, 250 + i * 100, 560, 72}; }

    int choiceAt(double x, double y) {
        for (int i = 0; i < 2; i++) { double[] b = choiceBox(i); if (x >= b[0] && x <= b[0] + b[2] && y >= b[1] && y <= b[1] + b[3]) return i; }
        return -1;
    }

    // ---------- timeline ----------
    void go(Step s) {
        step = s;
        st = 0;
        dlg = null;
        switch (s) {
            case TALK1: dlg = Script.badTalk1(); break;
            case TALK_V: dlg = Script.badVesper(); break;
            case TALK_A1: dlg = Script.badRewind(); break;
            case TALK_A2: dlg = Script.badStay(); break;
            case T_TALK1: dlg = Script.trueTalk1(); break;
            case T_OUT: dlg = Script.trueOutside(); break;
            case T_TALK3: dlg = Script.trueReveal(); break;
            case T_SHATTER: snapImg = snap(g -> { brightScene(g, true, 1); }); break;
            case REWIND: prepareRewind(); break;
            default: break;
        }
    }

    void update(double dt) {
        switch (step) {
            case INTRO:     if (st > 3.4) go(Step.TALK1); break;
            case TALK1:
                if (dlg.page >= 3) vineGrow = Math.min(1, vineGrow + dt * 0.35);
                if (!dlg.open) go(Step.VESPER_IN);
                break;
            case VESPER_IN: vineGrow = Math.min(1, vineGrow + dt * 0.2); if (st > 2.4) go(Step.TALK_V); break;
            case TALK_V:    vineGrow = Math.min(1, vineGrow + dt * 0.1); if (!dlg.open) go(Step.CHOICE); break;
            case CHOICE:    break;
            case TALK_A1:   if (!dlg.open) go(Step.REWIND); break;
            case REWIND:    if (st > REWIND_SEC && !finished) { finished = true; toLevel1.run(); } break;
            case TALK_A2:   if (!dlg.open) go(Step.BLACK_BAD); break;
            case BLACK_BAD: break;
            case T_DOOR:    if (st > 3.6) go(Step.T_TALK1); break;
            case T_TALK1:   if (!dlg.open) go(Step.T_SHATTER); break;
            case T_SHATTER: if (st > 3.0) go(Step.T_OUT); break;
            case T_OUT:     if (!dlg.open) go(Step.T_REVEAL); break;
            case T_REVEAL:  if (st > 3.8) go(Step.T_TALK3); break;
            case T_TALK3:   if (!dlg.open) go(Step.T_RUN); break;
            case T_RUN:     if (st > 5.0) go(Step.T_TITLE); break;
            default: break;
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
        g.setFill(Color.BLACK);
        g.fillRect(0, 0, W, H);
        switch (step) {
            case INTRO: {
                if (st < 1.0) brightScene(g, false, 1);
                else if (st < 2.6) { if (((int) (st * 9)) % 2 == 0) brightScene(g, false, 1); else wasteScene(g, true); snow(g, Math.min(1, (st - 1.0) / 1.2)); }
                else wasteScene(g, true);
                if (st > 0.9 && st < 1.1) { g.setFill(Color.rgb(255, 255, 255, 0.5)); g.fillRect(0, 0, W, H); }
                break;
            }
            case TALK1: case VESPER_IN: case TALK_V: case CHOICE: case TALK_A1: case TALK_A2:
                wasteScene(g, true);
                if (step == Step.VESPER_IN || step == Step.TALK_V || step == Step.CHOICE || step == Step.TALK_A1 || step == Step.TALK_A2) vesper(g, step == Step.VESPER_IN ? Math.min(1, st / 1.6) : 1);
                vines(g, vineGrow);
                if (step == Step.TALK_A2 && dlg != null && dlg.page >= 1) { g.setFill(Color.rgb(0, 0, 0, Math.min(0.85, (dlg.page - 0.0) * 0.35))); g.fillRect(0, 0, W, H); }
                break;
            case REWIND:
                drawRewind(g, st);
                break;
            case BLACK_BAD:
                drawTitleCard(g, Settings.tr("BAD ENDING", "坏结局"), Settings.tr("ETERNAL PUPPET", "永恒的傀儡"), "#E5484D");
                break;
            case T_DOOR: {
                double shake = st < 1.3 ? 0 : (rnd.nextDouble() - 0.5) * 12 * Math.min(1, (st - 1.3));
                g.save(); g.translate(shake, shake * 0.5);
                brightScene(g, false, 1);
                g.restore();
                filmPeel(g, st);
                double fall = Math.max(0, Math.min(1, (st - 1.3) / 1.1));
                if (fall > 0) { g.setFill(new LinearGradient(0, H - 340 * fall, 0, H, false, CycleMethod.NO_CYCLE, new Stop(0, Color.rgb(8, 6, 14, 0)), new Stop(1, Color.rgb(8, 6, 14, 0.92)))); g.fillRect(0, H - 340 * fall, W, 340 * fall); }
                double flood = st < 1.3 ? Math.sin(st / 1.3 * Math.PI) * 0.55 : 0;       // the white light of the opening door
                if (st < 0.9) flood = Math.min(1, st / 0.5) * 0.85;
                if (flood > 0) { g.setFill(Color.rgb(255, 255, 255, Math.min(0.95, flood))); g.fillRect(0, 0, W, H); }
                break;
            }
            case T_TALK1: {
                double p = dlg.pages.size() <= 1 ? 1 : (double) dlg.page / (dlg.pages.size() - 1);
                brightScene(g, true, 1);
                g.save(); g.setGlobalAlpha(Math.min(1, p * 1.2)); wasteScene(g, false); g.restore();       // the lawn withers into wild grass
                if (rnd.nextInt(100) < 14 + 30 * p) { g.setFill(Color.rgb(0, 0, 0, 0.35)); g.fillRect(0, 0, W, H); }   // lights flicker
                break;
            }
            case T_SHATTER:
                shatter(g, st);
                break;
            case T_OUT: case T_TALK2:
                wasteScene(g, false);
                figure(g, Cast.PLAYER, PLAYER_X, true, 0, 0, Math.abs(Math.sin(time * 5)) * 3);
                break;
            case T_REVEAL: case T_TALK3:
                drawReveal(g, step == Step.T_REVEAL ? Math.min(1, st / 2.0) : 1);
                break;
            case T_RUN:
                drawRun(g, st);
                break;
            case T_TITLE:
                drawTitleCard(g, Settings.tr("TRUE ENDING", "真结局"), Settings.tr("THE UNFINISHED GARDEN", "未完的乐园"), "#7DF9E6");
                break;
            default: break;
        }
        if (step == Step.CHOICE) drawChoice(g);
        if (dlg != null && dlg.open) dlg.draw(g);
    }

    // ----- scenes -----
    /** The dream garden. people = true: Leo, Clara, Max and the player stand in it. */
    void brightScene(GraphicsContext g, boolean fallen, double a) {
        g.setImageSmoothing(true);
        if (BG_FAKE != null) g.drawImage(BG_FAKE, 0, 0, W, H); else { g.setFill(Color.web("#0B2A4D")); g.fillRect(0, 0, W, H); }
        g.setImageSmoothing(false);
        g.setFill(Color.rgb(3, 10, 30, 0.18));
        g.fillRect(0, 0, W, H);
        double fall = fallen ? 1 : Math.max(0, Math.min(1, (st - 1.3) / 1.1));
        if (step == Step.T_DOOR || step == Step.T_TALK1 || step == Step.T_SHATTER) {
            double rot = 86 * fall;
            figure(g, Cast.LEO, 150, false, rot, 0, 0); figure(g, Cast.CLARA, 290, false, rot, 0, 0); figure(g, Cast.MAX, 430, false, rot, 0, 0);
        } else {
            figure(g, Cast.LEO, 150, false, 0, 0, 0); figure(g, Cast.CLARA, 290, false, 0, 0, 0); figure(g, Cast.MAX, 430, false, 0, 0, 0);
        }
        figure(g, Cast.PLAYER, PLAYER_X, true, 0, 0, 0);
    }

    /** The real, abandoned garden at night (fog, a pulsing glow at the Ferris wheel). puppets = the three stand still, hollow-eyed. */
    void wasteScene(GraphicsContext g, boolean puppets) {
        g.setImageSmoothing(true);
        if (BG_TRUE != null) g.drawImage(BG_TRUE, 0, 0, W, H); else { g.setFill(Color.web("#0C1218")); g.fillRect(0, 0, W, H); }
        g.setImageSmoothing(false);
        g.setFill(Color.rgb(6, 10, 22, 0.30));
        g.fillRect(0, 0, W, H);
        double pulse = 0.10 + 0.07 * Math.sin(time * 2.2);
        g.setFill(new RadialGradient(0, 0, 660, 253, 360, false, CycleMethod.NO_CYCLE, new Stop(0, Color.rgb(255, 170, 70, pulse)), new Stop(1, Color.rgb(255, 170, 70, 0))));
        g.fillOval(300, -110, 720, 726);
        Random r = new Random(4);                                    // drifting fog
        for (int i = 0; i < 9; i++) {
            double x = ((r.nextDouble() * (W + 400) + time * (8 + i * 3)) % (W + 400)) - 200, y = 380 + r.nextDouble() * 300;
            g.setFill(Color.rgb(160, 175, 190, 0.07));
            g.fillOval(x, y, 420, 90);
        }
        if (puppets) {
            double j = (int) (time * 8) % 2 == 0 ? 0 : 1;            // they hang there, with only a small twitch
            figure(g, Cast.LEO_P, 150, false, 0, 0, j); figure(g, Cast.CLARA_P, 290, false, 0, 0, -j); figure(g, Cast.MAX_P, 430, false, 0, 0, j);
            figure(g, Cast.PLAYER, PLAYER_X, true, 0, 0, 0);
        }
    }

    /** One standing person: feet at (centre of the 16 x 22 figure, GROUND). rot = degrees (lying down), dy = small hop. */
    void figure(GraphicsContext g, Cast.Look look, double left, boolean flip, double rot, double lift, double dy) {
        double w = 16 * SC, h = 22 * SC;
        g.setFill(Color.rgb(0, 0, 0, 0.30));
        g.fillOval(left + 4, GROUND - 6, w - 8, 14);
        g.save();
        g.translate(left + w / 2, GROUND - lift - dy);
        if (rot != 0) g.rotate(flip ? -rot : rot);
        g.scale(flip ? -1 : 1, 1);
        Cast.person(g, -w / 2, -h, SC, look, true, false);
        g.restore();
    }

    void snow(GraphicsContext g, double k) {
        for (int y = 0; y < H; y += 16)
            for (int x = 0; x < W; x += 16) {
                int v = rnd.nextInt(256);
                g.setFill(Color.rgb(v, v, v, 0.20 + 0.55 * k * rnd.nextDouble()));
                g.fillRect(x, y, 16, 16);
            }
    }

    /** The picture peels like old film: bright bars that scroll down. */
    void filmPeel(GraphicsContext g, double t) {
        if (t < 1.0) return;
        double k = Math.min(1, (t - 1.0) / 1.2);
        g.setFill(Color.rgb(255, 255, 255, 0.10 * k));
        for (int i = 0; i < 6; i++) g.fillRect(0, ((t * 400 + i * 130) % (H + 60)) - 30, W, 6 + i * 2);
        g.setFill(Color.rgb(0, 0, 0, 0.5 * k));
        g.fillRect(0, 0, 26 * k, H); g.fillRect(W - 26 * k, 0, 26 * k, H);
    }

    /** Dark vines grow from the bottom and wrap around the player (gr = 0..1). */
    void vines(GraphicsContext g, double gr) {
        if (gr <= 0) return;
        Random r = new Random(3);
        double tx = PLAYER_X + 48, ty = GROUND - 70;
        for (int i = 0; i < 10; i++) {
            double bx = 560 + r.nextDouble() * 700, sway = r.nextDouble() * 6.28, reach = Math.min(1, gr * (0.6 + 0.4 * r.nextDouble()));
            double endX = tx + Math.cos(i * 1.3) * 44, endY = ty + (i - 5) * 18;
            double x0 = bx, y0 = H + 10;
            int n = 28;
            for (int k = 1; k <= n; k++) {
                double u = (double) k / n;
                if (u > reach) break;
                double ex = bx + (endX - bx) * u + Math.sin(u * 9 + sway + time * 1.5) * 20 * (1 - u * 0.4);
                double ey = (H + 10) + (endY - (H + 10)) * u;
                g.setStroke(Color.web("#0C2417"));
                g.setLineWidth(9 * (1 - u * 0.5));
                g.strokeLine(x0, y0, ex, ey);
                g.setStroke(Color.web("#1F7A45"));
                g.setLineWidth(3 * (1 - u * 0.5));
                g.strokeLine(x0, y0, ex, ey);
                if (k % 4 == 0) { g.setFill(Color.web("#2FBF6B")); g.fillOval(ex + (k % 8 == 0 ? 3 : -11), ey - 3, 9, 6); }
                x0 = ex; y0 = ey;
            }
        }
    }

    /** Vesper (the psychic) steps out of a glowing crack in the dark. a = 0..1 */
    void vesper(GraphicsContext g, double a) {
        double cx = 1130;
        Random r = new Random(8);
        double[] xs = new double[14], ys = new double[14];
        for (int i = 0; i < 14; i++) { xs[i] = cx + (r.nextDouble() - 0.5) * 60 * (i % 2 == 0 ? 1 : 0.4); ys[i] = 90 + i * 34; }
        int shown = Math.max(1, (int) (13 * a));
        for (int pass = 0; pass < 3; pass++) {
            g.setStroke(pass == 0 ? Color.rgb(39, 224, 255, 0.18 * a) : pass == 1 ? Color.rgb(39, 224, 255, 0.45 * a) : Color.rgb(255, 255, 255, 0.95 * a));
            g.setLineWidth(pass == 0 ? 26 : pass == 1 ? 9 : 3);
            for (int i = 0; i < shown; i++) g.strokeLine(xs[i], ys[i], xs[i + 1], ys[i + 1]);
        }
        g.setFill(new RadialGradient(0, 0, cx, 330, 260, false, CycleMethod.NO_CYCLE, new Stop(0, Color.rgb(39, 224, 255, 0.28 * a)), new Stop(1, Color.rgb(39, 224, 255, 0))));
        g.fillOval(cx - 260, 70, 520, 520);
        if (VESPER != null) {
            g.save(); g.setGlobalAlpha(a);
            g.drawImage(VESPER, cx - 150, GROUND - 330 + 18, 300, 300);
            g.restore();
        }
    }

    /** Two choices of the bad ending. */
    void drawChoice(GraphicsContext g) {
        String[] t = {Settings.tr("[1] REWIND TIME", "[1] 重来：回到刚踏入这里的那一刻"), Settings.tr("[2] STAY IN THE GARDEN", "[2] 留下：永远留在这里")};
        for (int i = 0; i < 2; i++) { double[] b = choiceBox(i); HomeScreen.techButton(g, b[0], b[1], b[2], b[3], t[i], choice == i); }
    }

    void drawTitleCard(GraphicsContext g, String top, String name, String hex) {
        double a = Math.min(1, st / 1.5);
        g.setFill(Color.BLACK);
        g.fillRect(0, 0, W, H);
        g.setTextAlign(TextAlignment.CENTER);
        boolean zh = Settings.subZh;
        g.setFont(zh ? Assets.cjk(34, true) : Dialogue.font(34));
        g.setFill(Color.web(hex, a));
        g.fillText(top, W / 2.0, 300);
        g.setFont(zh ? Assets.cjk(52, true) : Dialogue.font(46));
        g.setFill(Color.web("#F2F6FF", a));
        g.fillText(name, W / 2.0, 380);
        if (st > 2.5 && (int) (time * 2) % 2 == 0) {
            g.setFont(Dialogue.font(14));
            g.setFill(Color.web("#7DEBFF"));
            g.fillText("PRESS ENTER OR CLICK", W / 2.0, 520);
        }
        g.setTextAlign(TextAlignment.LEFT);
    }

    // ----- true ending: the mirror breaks -----
    void shatter(GraphicsContext g, double t) {
        wasteScene(g, false);
        int cols = 10, rows = 6;
        double cw = (double) W / cols, ch = (double) H / rows;
        Random r = new Random(5);
        if (t < 0.7) {                                               // cracks spread from the middle
            g.setStroke(Color.rgb(255, 255, 255, 0.9));
            g.setLineWidth(2);
            g.drawImage(snapImg, 0, 0);
            for (int i = 0; i < 14; i++) {
                double ang = i * 0.45 + r.nextDouble() * 0.3, len = (120 + r.nextDouble() * 520) * (t / 0.7);
                g.strokeLine(W / 2.0, H / 2.0, W / 2.0 + Math.cos(ang) * len, H / 2.0 + Math.sin(ang) * len);
            }
            return;
        }
        for (int j = 0; j < rows; j++)
            for (int i = 0; i < cols; i++)
                for (int tri = 0; tri < 2; tri++) {
                    double x = i * cw, y = j * ch;
                    double[] px = tri == 0 ? new double[]{x, x + cw, x} : new double[]{x + cw, x + cw, x};
                    double[] py = tri == 0 ? new double[]{y, y, y + ch} : new double[]{y, y + ch, y + ch};
                    double cx = (px[0] + px[1] + px[2]) / 3, cy = (py[0] + py[1] + py[2]) / 3;
                    double dist = Math.hypot(cx - W / 2.0, cy - H / 2.0) / W, delay = 0.7 + dist * 0.9 + r.nextDouble() * 0.3;
                    double vx = (r.nextDouble() - 0.5) * 300, rv = (r.nextDouble() - 0.5) * 180;
                    double lt = t - delay;
                    if (lt > 1.4) continue;
                    double dx = lt > 0 ? vx * lt : 0, dy = lt > 0 ? lt * lt * 900 : 0, rot = lt > 0 ? rv * lt : 0, al = lt > 0 ? Math.max(0, 1 - lt / 1.4) : 1;
                    g.save();
                    g.setGlobalAlpha(al);
                    g.translate(cx + dx, cy + dy);
                    g.rotate(rot);
                    g.translate(-cx, -cy);
                    g.beginPath(); g.moveTo(px[0], py[0]); g.lineTo(px[1], py[1]); g.lineTo(px[2], py[2]); g.closePath(); g.clip();
                    g.drawImage(snapImg, x, y, cw, ch, x, y, cw, ch);
                    g.restore();
                    g.save();
                    g.setGlobalAlpha(al * 0.6);
                    g.setStroke(Color.web("#BFF6FF"));
                    g.setLineWidth(1);
                    g.translate(cx + dx, cy + dy); g.rotate(rot); g.translate(-cx, -cy);
                    g.strokePolygon(px, py, 3);
                    g.restore();
                }
    }

    // ----- true ending: the bench under the Ferris wheel (silhouettes only) -----
    void drawReveal(GraphicsContext g, double k) {
        wasteScene(g, false);
        g.setFill(Color.rgb(0, 0, 0, 0.35));                                           // night closes in
        g.fillRect(0, 0, W, H);
        double lx = 975, ly = 520;                                                     // moonlight on the bench
        g.setFill(new RadialGradient(0, 0, lx, ly, 260, false, CycleMethod.NO_CYCLE,
                new Stop(0, Color.rgb(200, 225, 255, 0.40 * k)), new Stop(1, Color.rgb(200, 225, 255, 0))));
        g.fillOval(lx - 260, ly - 260, 520, 520);
        g.setFill(Color.web("#2A2230"));                                               // the bench
        g.fillRect(lx - 120, ly + 74, 240, 10);
        g.fillRect(lx - 112, ly + 84, 8, 26); g.fillRect(lx + 104, ly + 84, 8, 26);
        Cast.Look[] who = {Cast.LEO_P, Cast.CLARA_P, Cast.MAX_P};
        double[] tilt = {-14, 6, 16};
        for (int i = 0; i < 3; i++) {                                                  // slumped, dim, hollow-eyed
            g.save();
            g.setGlobalAlpha(k);
            g.translate(lx - 80 + i * 80, ly + 78);
            g.rotate(tilt[i]);
            g.setGlobalAlpha(0.72 * k);
            Cast.person(g, -30, -78, 4, who[i], false, false);
            g.restore();
        }
        figure(g, Cast.PLAYER, 520, false, 0, 0, Math.abs(Math.sin(time * 3)) * 2);
        double pulse = 0.5 + 0.5 * Math.sin(time * 6);                                 // a heartbeat in the dark corners
        g.setFill(new RadialGradient(0, 0, W / 2.0, H / 2.0, 760, false, CycleMethod.NO_CYCLE,
                new Stop(0.55, Color.rgb(0, 0, 0, 0)), new Stop(1, Color.rgb(0, 0, 0, 0.55 + 0.15 * pulse * k))));
        g.fillRect(0, 0, W, H);
        if (step == Step.T_REVEAL && st > 1.2) {
            g.setFill(Color.web("#E5484D"));
            g.fillOval(560, GROUND - 22 * SC - 60, 44, 44);
            g.setFill(Color.WHITE);
            g.setTextAlign(TextAlignment.CENTER);
            g.setFont(Dialogue.font(30));
            g.fillText("!", 582, GROUND - 22 * SC - 26);
            g.setTextAlign(TextAlignment.LEFT);
        }
    }

    void drawRun(GraphicsContext g, double t) {
        wasteScene(g, false);
        double x = -260 + t * 330, bob = Math.abs(Math.sin(t * 10)) * 10;
        g.setFill(Color.rgb(0, 0, 0, 0.3));
        g.fillOval(x + 60, GROUND - 4, 150, 16);
        g.setImageSmoothing(false);
        if (RUN != null) g.drawImage(RUN, x, GROUND - 270 - bob + 14, 270, 270);
        else figure(g, Cast.PLAYER, x, false, 0, 0, bob);
        double fade = Math.max(0, (t - 3.6) / 1.4);
        if (fade > 0) { g.setFill(Color.rgb(0, 0, 0, Math.min(1, fade))); g.fillRect(0, 0, W, H); }
    }

    // ----- bad ending: the time rift (the screen rewinds like an old tape, slow at first, then faster and faster) -----
    static final double REWIND_SEC = 15;

    void prepareRewind() {
        rewindFrames = new ArrayList<>(history);
        try {                                                                   // the first picture of Level 1: its introduction
            Level1 tmp = new Level1(() -> { });
            tmp.draw();
            rewindFrames.add(0, tmp.canvas.snapshot(null, null));
        } catch (Exception ignored) { }
    }

    void drawRewind(GraphicsContext g, double t) {
        double u = Math.min(1, t / REWIND_SEC), speed = 0.15 + 3.2 * u * u;
        LocalDateTime shown = LocalDateTime.now().minusSeconds((long) (3000 * Math.pow(u, 2.2)));
        int n = rewindFrames.size();
        g.setImageSmoothing(true);
        if (n > 0) {
            double pos = (n - 1) * (1 - Math.pow(u, 1.6));
            int i0 = (int) Math.floor(pos), i1 = Math.min(n - 1, i0 + 1);
            g.drawImage(rewindFrames.get(i0), 0, 0, W, H);
            if (i1 != i0) { g.save(); g.setGlobalAlpha(pos - i0); g.drawImage(rewindFrames.get(i1), 0, 0, W, H); g.restore(); }
        } else { g.setFill(Color.web("#10161C")); g.fillRect(0, 0, W, H); }
        g.setImageSmoothing(false);
        Random r = new Random((long) (t * 30));                                // tape glitches get stronger with the speed
        int bands = (int) (4 + 26 * Math.min(1, speed / 3.0));
        for (int i = 0; i < bands; i++) {
            double sy = r.nextDouble() * H, sh = 6 + r.nextDouble() * 40, dx = (r.nextDouble() - 0.5) * 120 * Math.min(1, speed / 2);
            g.setFill(Color.rgb(r.nextInt(2) == 0 ? 0 : 255, 255, 255, 0.08 + 0.10 * Math.min(1, speed / 3)));
            g.fillRect(dx, sy, W, sh);
        }
        g.setFill(Color.rgb(0, 255, 255, 0.06)); g.fillRect(-6 * speed, 0, W, H);        // colour split
        g.setFill(Color.rgb(255, 0, 160, 0.06)); g.fillRect(6 * speed, 0, W, H);
        g.setFill(Color.rgb(0, 0, 0, 0.14));
        for (double y = 0; y < H; y += 4) g.fillRect(0, y, W, 1);
        double trackY = (t * 160 * speed) % (H + 80) - 40;                      // the tracking bar
        g.setFill(Color.rgb(255, 255, 255, 0.16));
        g.fillRect(0, trackY, W, 26);
        g.setFont(Dialogue.font(28));
        g.setFill(Color.web("#E8FBFF"));
        g.fillText(speed > 1.4 ? "<<< REWIND" : "<< REWIND", 50, 80);
        g.setFont(Dialogue.font(22));
        g.fillText(shown.format(DateTimeFormatter.ofPattern("yyyy.MM.dd  HH:mm:ss")), 50, 120);
        if (t > REWIND_SEC - 1.0) { g.setFill(Color.rgb(255, 255, 255, Math.min(1, (t - (REWIND_SEC - 1.0)) / 1.0))); g.fillRect(0, 0, W, H); }
    }
}
