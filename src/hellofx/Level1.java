package hellofx;

import javafx.animation.AnimationTimer;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.ArcType;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import javafx.stage.Stage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import static hellofx.Main.H;
import static hellofx.Main.W;

// =====================================================================
//   LEVEL 1 - maze (ported from Swing to a JavaFX Canvas)
//   Controls: arrow keys OR the on-screen arrow pad (mouse / touch).
//   SPACE / ENTER / click = advance dialogue.
// =====================================================================
class Level1 implements Level {

    // layout
    static final int W = 1280, H = 720, HUD = 60;
    static final int T = 44, COLS = 29, ROWS = 15;      // tile size, maze size (COLS / ROWS must be odd)
    static final int[] DX = {0, 0, -1, 1}, DY = {-1, 1, 0, 0}; // 0=up 1=down 2=left 3=right
    static final double STEP = 0.016;                   // fixed logic step (seconds)

    enum State { PLAY, WIN }
    State state = State.PLAY;

    // NPC (edit the lines here)
    static class Npc {
        int c, r, type; String name; String[] lines; boolean near;
        Npc(int c, int r, int type, String name, String... lines) {
            this.c = c; this.r = r; this.type = type; this.name = name; this.lines = lines;
        }
    }

    // ---------- game data ----------
    boolean[][] wall, orb;
    int keyC, keyR, goalC = COLS - 2, goalR = ROWS - 2;
    boolean hasKey; int energy;
    double px, py; int tc, tr; boolean moving;
    int keyDir = -1, padDir = -1;
    List<Npc> npcs = new ArrayList<>();
    Npc talking; int dlgIdx;
    long toastUntil; String toast = "";
    final Dialogue intro = Script.stage1Intro();
    Dialogue mid;                      // Clara / Max talk while the player explores (see startMid)
    boolean introHint;
    int totalEnergy;                   // how many orbs were placed this round
    double time;                       // animation clock (seconds)
    Image imgEnergy;                   // optional: put energy.png in your resources folder
    final Random rnd = new Random();
    final int padX = 100, padY = H - 95;

    final Runnable onDone;
    final Canvas canvas = new Canvas(W, H);
    final StackPane view = new StackPane(canvas);
    AnimationTimer timer;
    long winAt;
    boolean done;

    Level1(Runnable onDone) {
        this.onDone = onDone;
        Progress.reset();                  // Level 1 = the start of a new run: total energy starts again from 0
        view.setMinSize(W, H); view.setPrefSize(W, H); view.setMaxSize(W, H);
        imgEnergy = Assets.image("energy.png", false);   // optional; falls back to the glowing orb
        canvas.setOnMousePressed(e -> mousePressed(e.getX(), e.getY()));
        canvas.setOnMouseReleased(e -> padDir = -1);
        newGame();
    }

    @Override public Node view() { return view; }
    @Override public double[] doorCenter() { return new double[]{goalC * T + T / 2.0, goalR * T + HUD + T / 2.0}; }

    @Override public void begin() {
        timer = new AnimationTimer() {
            long last = 0; double acc = 0;
            @Override public void handle(long now) {
                if (last == 0) { last = now; return; }
                acc += Math.min((now - last) / 1e9, 0.25);
                last = now;
                while (acc >= STEP) { step(); acc -= STEP; }
                draw();
            }
        };
        timer.start();
    }

    @Override public void end() { if (timer != null) timer.stop(); }

    void finish() {
        if (done) return;
        done = true;
        onDone.run();
    }

    // ---------- colours ----------
    static Color rgb(int r, int g, int b) { return Color.rgb(r, g, b); }
    static Color rgba(int r, int g, int b, int a) { return Color.rgb(r, g, b, a / 255.0); }

    // maze generation
    void newGame() {
        wall = new boolean[ROWS][COLS];
        orb = new boolean[ROWS][COLS];
        for (boolean[] row : wall) Arrays.fill(row, true);

        // randomized DFS
        Deque<int[]> st = new ArrayDeque<>();
        wall[1][1] = false; st.push(new int[]{1, 1});
        while (!st.isEmpty()) {
            int[] cur = st.peek();
            List<Integer> opts = new ArrayList<>();
            for (int d = 0; d < 4; d++) {
                int nc = cur[0] + DX[d] * 2, nr = cur[1] + DY[d] * 2;
                if (nc > 0 && nr > 0 && nc < COLS - 1 && nr < ROWS - 1 && wall[nr][nc]) opts.add(d);
            }
            if (opts.isEmpty()) { st.pop(); continue; }
            int d = opts.get(rnd.nextInt(opts.size()));
            wall[cur[1] + DY[d]][cur[0] + DX[d]] = false;
            wall[cur[1] + DY[d] * 2][cur[0] + DX[d] * 2] = false;
            st.push(new int[]{cur[0] + DX[d] * 2, cur[1] + DY[d] * 2});
        }
        // open a few extra gaps for complexity
        for (int i = 0; i < 30; i++) {
            int c = 1 + rnd.nextInt(COLS - 2), r = 1 + rnd.nextInt(ROWS - 2);
            if (wall[r][c] && ((!wall[r - 1][c] && !wall[r + 1][c]) || (!wall[r][c - 1] && !wall[r][c + 1])))
                wall[r][c] = false;
        }

        int[][] dist = bfs(1, 1);
        int max = 0;
        for (int r = 0; r < ROWS; r++) for (int c = 0; c < COLS; c++) max = Math.max(max, dist[r][c]);

        // key somewhere in the middle-to-far distance range
        List<int[]> cand = new ArrayList<>();
        for (int r = 1; r < ROWS - 1; r++) for (int c = 1; c < COLS - 1; c++)
            if (dist[r][c] >= max * 0.5 && dist[r][c] <= max * 0.8 && !(c == goalC && r == goalR))
                cand.add(new int[]{c, r});
        int[] k = cand.get(rnd.nextInt(cand.size()));
        keyC = k[0]; keyR = k[1];

        // energy: only OFF the required route (start -> key -> goal), so they're always optional
        Set<Integer> route = new HashSet<>();
        traceRoute(dist, keyC, keyR, route);                 // start -> key
        traceRoute(bfs(keyC, keyR), goalC, goalR, route);    // key -> goal
        List<int[]> dead = new ArrayList<>(), side = new ArrayList<>();
        for (int rr = 1; rr < ROWS - 1; rr++) for (int cc = 1; cc < COLS - 1; cc++) {
            if (wall[rr][cc] || route.contains(rr * COLS + cc)) continue;
            int open = 0;
            for (int d = 0; d < 4; d++) if (!wall[rr + DY[d]][cc + DX[d]]) open++;
            (open == 1 ? dead : side).add(new int[]{cc, rr});
        }
        Collections.shuffle(dead, rnd); Collections.shuffle(side, rnd);
        int placed = 0;
        for (int[] p : dead) { if (placed >= 8) break; orb[p[1]][p[0]] = true; placed++; }
        for (int[] p : side) { if (placed >= 16) break; orb[p[1]][p[0]] = true; placed++; }

        totalEnergy = placed;
        Progress.total[0] = totalEnergy;
        Progress.got[0] = 0;

        // NPCs (placeholder dialogue - fill in later)
        npcs.clear();
        String[] names = {"SPEAKER NAME", "SPEAKER NAME"};
        for (int i = 0; i < 2; i++) {
            for (int tries = 0; tries < 500; tries++) {
                int cc = 1 + rnd.nextInt(COLS - 2), rr = 1 + rnd.nextInt(ROWS - 2);
                boolean ok = !wall[rr][cc] && dist[rr][cc] > 8 && !(cc == keyC && rr == keyR)
                        && !(cc == goalC && rr == goalR);
                for (Npc o : npcs) if (Math.abs(o.c - cc) + Math.abs(o.r - rr) < 6) ok = false;
                if (ok) { npcs.add(new Npc(cc, rr, i, names[i], "........")); break; }
            }
        }

        tc = 1; tr = 1; px = T; py = T; moving = false;
        hasKey = false; energy = 0; talking = null; keyDir = padDir = -1;
        state = State.PLAY;
    }

    void traceRoute(int[][] d, int c, int r, Set<Integer> out) {
        while (true) {
            out.add(r * COLS + c);
            if (d[r][c] <= 0) break;
            for (int i = 0; i < 4; i++) {
                int nc = c + DX[i], nr = r + DY[i];
                if (!wall[nr][nc] && d[nr][nc] == d[r][c] - 1) { c = nc; r = nr; break; }
            }
        }
    }

    int[][] bfs(int sc, int sr) {
        int[][] d = new int[ROWS][COLS];
        for (int[] row : d) Arrays.fill(row, -1);
        Deque<int[]> q = new ArrayDeque<>();
        d[sr][sc] = 0; q.add(new int[]{sc, sr});
        while (!q.isEmpty()) {
            int[] cur = q.poll();
            for (int i = 0; i < 4; i++) {
                int nc = cur[0] + DX[i], nr = cur[1] + DY[i];
                if (nc >= 0 && nr >= 0 && nc < COLS && nr < ROWS && !wall[nr][nc] && d[nr][nc] < 0) {
                    d[nr][nc] = d[cur[1]][cur[0]] + 1; q.add(new int[]{nc, nr});
                }
            }
        }
        return d;
    }

    // ================= game loop =================
    void step() {
        time += STEP;
        if (!intro.open && !introHint) { introHint = true; say("ARROW KEYS OR THE PAD: MOVE"); }
        if (state == State.WIN) {                       // level clear: wait a moment, then go to the next level
            if (!done && System.currentTimeMillis() - winAt > 2500) finish();
            return;
        }
        if (talking == null && !intro.open && !(mid != null && mid.open)) {
            if (moving) {
                double tx = tc * T, ty = tr * T, s = 5;
                px += Math.max(-s, Math.min(s, tx - px));
                py += Math.max(-s, Math.min(s, ty - py));
                if (px == tx && py == ty) { moving = false; arrive(); }
            }
            if (!moving && talking == null && state == State.PLAY) {
                int d = padDir >= 0 ? padDir : keyDir;
                if (d >= 0) {
                    int nc = tc + DX[d], nr = tr + DY[d];
                    if (!wall[nr][nc]) { tc = nc; tr = nr; moving = true; }
                }
            }
        }
    }

    void arrive() {
        if (orb[tr][tc]) { orb[tr][tc] = false; energy++; Progress.got[0] = energy; startMid(); }
        if (tc == keyC && tr == keyR && !hasKey) { hasKey = true; say("YOU FOUND THE KEY!"); }
        if (tc == goalC && tr == goalR) {
            if (hasKey) { state = State.WIN; winAt = System.currentTimeMillis(); }
            else say("FIND THE KEY FIRST!");
        }
        for (Npc n : npcs) {
            boolean near = Math.abs(n.c - tc) + Math.abs(n.r - tr) <= 1;
            if (near && !n.near) startMid();
            n.near = near;
        }
    }

    /** The conversation of Stage 1 starts once: at the first Energy, or when the player meets somebody. */
    void startMid() { if (mid == null) mid = Script.stage1Mid(); }

    void say(String s) { toast = s; toastUntil = System.currentTimeMillis() + 2000; }

    void advanceDialogue() {
        if (talking == null) return;
        if (++dlgIdx >= talking.lines.length) talking = null;
    }

    // ================= rendering =================
    void draw() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.setImageSmoothing(false);
        g.setFill(Color.BLACK);
        g.fillRect(0, 0, W, H);

        drawWorld(g);
        drawHud(g);
        drawPad(g);
        if (talking != null) drawDialogue(g);
        if (System.currentTimeMillis() < toastUntil && talking == null)
            txt(g, toast, W / 2, H - 25, font(22), Color.WHITE, true, true);
        if (state == State.WIN) drawWin(g);
        intro.draw(g);
        if (mid != null) mid.draw(g);
    }

    /** Pixel font snapped to multiples of 8px (keeps it crisp); falls back to a bold monospaced font. */
    Font font(int s) {
        int sz = Math.max(8, Math.round(s * 0.6f / 8f) * 8);
        Font f = Assets.pixel(sz);
        return f != null ? f : Font.font("Monospaced", FontWeight.BOLD, s);
    }

    void txt(GraphicsContext g, String s, double x, double y, Font f, Color c, boolean center, boolean shadow) {
        txt(g, s, x, y, f, c, center ? TextAlignment.CENTER : TextAlignment.LEFT, shadow);
    }

    void txt(GraphicsContext g, String s, double x, double y, Font f, Color c, TextAlignment al, boolean shadow) {
        g.setFont(f);
        g.setTextAlign(al);
        if (shadow) { g.setFill(rgba(0, 0, 0, 160)); g.fillText(s, x + 2, y + 2); }
        g.setFill(c);
        g.fillText(s, x, y);
        g.setTextAlign(TextAlignment.LEFT);
    }

    // ----- world -----
    void drawWorld(GraphicsContext g) {
        g.setFill(rgb(40, 25, 20)); g.fillRect(0, HUD, W, H - HUD);   // covers the strip beside the maze
        for (int r = 0; r < ROWS; r++) for (int c = 0; c < COLS; c++) {
            int x = c * T, y = r * T + HUD;
            if (wall[r][c]) drawWall(g, x, y, c, r); else drawGrass(g, x, y, c, r);
        }
        // START / GOAL signs
        sign(g, 1, 1, "START", true);
        drawDoor(g, goalC, goalR);
        if (!hasKey) drawKey(g, keyC, keyR);
        // energy
        for (int r = 0; r < ROWS; r++) for (int c = 0; c < COLS; c++)
            if (orb[r][c]) drawEnergy(g, c * T + T / 2.0, r * T + HUD + T / 2.0, c * 7 + r * 3);
        // NPCs: Max and Clara (the same figures as in the dialogue, the prologue and the endings)
        g.setImageSmoothing(false);
        for (Npc n : npcs)
            g.drawImage(Sprites.of(n.type == 0 ? Cast.MAX : Cast.CLARA, n.type == 0 ? "max" : "clara", Sprites.STAND),
                    n.c * T + (T - 32) / 2, n.r * T + HUD + T - 44 - 1);
        // player: the same figure in every level (32 x 44 pixels): spiky black hair, round glasses, black uniform, backpack
        g.drawImage(Sprites.player(((int) (time * 6)) % 2 == 0 ? Sprites.STAND : Sprites.WALK_A),
                (int) px + (T - 32) / 2, (int) py + HUD + T - 44 - 1);
    }

    void drawGrass(GraphicsContext g, int x, int y, int c, int r) {
        g.setFill(rgb(125, 215, 85)); g.fillRect(x, y, T, T);
        int h = (c * 73 + r * 151 + c * r * 7) % 11;
        if (h < 3) {
            g.setFill(rgb(70, 170, 60));
            int ox = x + 8 + h * 6, oy = y + 22;
            g.fillRect(ox, oy, 3, 8); g.fillRect(ox + 6, oy + 3, 3, 5); g.fillRect(ox - 6, oy + 3, 3, 5);
        }
    }

    void drawWall(GraphicsContext g, int x, int y, int c, int r) {
        g.setFill(rgb(40, 25, 20)); g.fillRect(x, y, T, T);
        g.setFill(rgb(165, 95, 55)); g.fillRect(x + 2, y + 2, T - 4, T - 4);
        g.setFill(rgb(190, 120, 70));
        for (int i = 0; i < 6; i++) {
            int hx = (c * 31 + r * 17 + i * 13) % 8, hy = (c * 11 + r * 29 + i * 7) % 8;
            g.fillRect(x + 3 + hx * 5, y + 3 + hy * 5, 4, 4);
        }
        g.setFill(rgb(125, 70, 40));
        for (int i = 0; i < 5; i++) {
            int hx = (c * 19 + r * 23 + i * 5) % 8, hy = (c * 37 + r * 13 + i * 11) % 8;
            g.fillRect(x + 3 + hx * 5, y + 3 + hy * 5, 4, 4);
        }
    }

    void sign(GraphicsContext g, int c, int r, String s, boolean active) {
        int x = c * T - 3, y = r * T + HUD + 8;
        g.setFill(active ? rgb(30, 90, 40) : rgb(90, 100, 90));
        g.fillRect(x, y, T + 6, 24);
        txt(g, s, x + (T + 6) / 2, y + 17, font(13), active ? Color.WHITE : rgb(190, 190, 190), true, false);
    }

    // ----- key icon: golden key with twinkling sparkles -----
    void drawKey(GraphicsContext g, int c, int r) {
        g.save();
        g.translate(c * T + T / 2.0, r * T + HUD + T / 2.0);
        g.scale(T / 40.0, T / 40.0);

        Color gold = rgb(245, 170, 20);
        g.setStroke(gold);
        g.setLineWidth(3.5);
        g.strokeOval(-14, -6, 12, 12);               // ring (head)
        g.setFill(gold);
        g.fillRect(-3, -2, 19, 4);                   // shaft
        g.fillRect(10, 2, 3, 5);                     // teeth
        g.fillRect(14, 2, 3, 4);

        double t1 = 3 + 2 * Math.abs(Math.sin(time * 3)), t2 = 3 + 2 * Math.abs(Math.cos(time * 3));
        g.setFill(rgb(255, 225, 90));                // sparkles
        star(g, -17, -10, t1);
        star(g, 18, 9, t2);

        g.restore();
    }

    // ----- goal door: purple arched door; gold padlock until the key is found -----
    void drawDoor(GraphicsContext g, int c, int r) {
        g.save();
        g.translate(c * T, r * T + HUD);
        g.scale(T / 40.0, T / 40.0);
        int dx = 5, dy = 1;                          // door box: 30 x 38 (in 40px units)
        int cx = dx + 15;

        if (hasKey) {                                // unlocked: soft glow
            g.setFill(rgba(255, 240, 150, 90));
            g.fillOval(-4, -4, 48, 48);
        }
        g.setFill(rgb(45, 25, 85));                  // outline
        g.fillArc(dx, dy, 30, 30, 0, 180, ArcType.ROUND); g.fillRect(dx, dy + 15, 30, 23);
        g.setFill(hasKey ? rgb(150, 110, 225) : rgb(115, 75, 185));   // body
        g.fillArc(dx + 2, dy + 2, 26, 26, 0, 180, ArcType.ROUND); g.fillRect(dx + 2, dy + 15, 26, 21);
        g.setFill(rgba(150, 115, 215, hasKey ? 0 : 255));              // left highlight
        g.fillRect(dx + 2, dy + 15, 3, 21);

        if (!hasKey) {                               // padlock
            int cy = dy + 24;
            g.setStroke(rgb(245, 175, 25));
            g.setLineWidth(2.5);
            g.strokeArc(cx - 4, cy - 10, 8, 10, 0, 180, ArcType.OPEN);
            g.strokeLine(cx - 4, cy - 5, cx - 4, cy - 2);
            g.strokeLine(cx + 4, cy - 5, cx + 4, cy - 2);
            g.setFill(rgb(245, 175, 25));
            g.fillRoundRect(cx - 7, cy - 2, 14, 11, 3, 3);
            g.setFill(rgb(110, 70, 10));
            g.fillRect(cx - 1, cy + 2, 2, 4);
        } else {                                     // door knob
            g.setFill(rgb(245, 175, 25));
            g.fillOval(dx + 21, dy + 23, 5, 5);
        }
        g.restore();
    }

    // ----- energy orb -----
    /** Energy: image if present, otherwise a glowing orb. Scaled to fit a 40px tile. */
    void drawEnergy(GraphicsContext g, double x, double y, int i) {
        g.save();
        double k = 0.6 * T / 40.0;                                   // fit the tile
        double bob = Math.sin(time * 3 + i) * 4;                     // up/down floating
        g.translate(x, y + bob * k);
        g.scale(k, k);

        if (imgEnergy != null) {
            g.drawImage(imgEnergy, -26, -26, 52, 52);
        } else {
            g.setFill(rgba(139, 92, 246, 64));                       // glow
            g.fillOval(-26, -26, 52, 52);
            g.setFill(new RadialGradient(0, 0, -5, -6, 20, false, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.WHITE), new Stop(0.4, rgb(196, 168, 255)), new Stop(1, rgb(124, 58, 237))));
            g.fillOval(-16, -16, 32, 32);
            g.setFill(Color.WHITE);                                  // lightning bolt
            g.fillPolygon(new double[]{3, -6, -1, -4, 6, 1}, new double[]{-11, 2, 2, 11, -3, -3}, 6);
        }
        sparkles(g, 0, 0, 30, 26, Color.WHITE, rgb(0x7C, 0xE8, 0xF0));
        g.restore();
    }

    /** 4-point star (uses the current fill). */
    void star(GraphicsContext g, double cx, double cy, double r) {
        double s = r * 0.28;
        g.fillPolygon(new double[]{cx, cx + s, cx + r, cx + s, cx, cx - s, cx - r, cx - s},
                new double[]{cy - r, cy - s, cy, cy + s, cy + r, cy + s, cy, cy - s}, 8);
    }

    /** Sparkles orbiting an item. */
    void sparkles(GraphicsContext g, double cx, double cy, double rx, double ry, Color a, Color b) {
        for (int i = 0; i < 4; i++) {
            double ang = time * 2 + i * Math.PI / 2;
            g.setFill(i % 2 == 0 ? a : b);
            star(g, cx + Math.cos(ang) * rx, cy + Math.sin(ang) * ry, 3 + 3 * Math.abs(Math.sin(time * 4 + i)));
        }
    }

    // HUD
    void drawHud(GraphicsContext g) {
        g.setFill(rgb(70, 165, 255)); g.fillRect(0, 0, W, HUD);
        cloud(g, 560, -4); cloud(g, 800, 8);        // (none on the left: the missions are written there)
        txt(g, "LEVEL 1", W / 2, 42, font(44), Color.WHITE, true, true);

        // top-left: the two missions, top-right: total energy of the whole game (white text on the blue header)
        Hud.stripLeft(g, energy, totalEnergy, hasKey);
        Hud.stripRight(g, W - 8);
    }

    void cloud(GraphicsContext g, int x, int y) {
        g.setFill(Color.WHITE);
        g.fillRect(x, y + 12, 130, 14); g.fillRect(x + 14, y + 4, 90, 10); g.fillRect(x + 30, y, 40, 6);
        g.setFill(rgb(200, 225, 250)); g.fillRect(x + 6, y + 24, 118, 4);
    }

    // on screen arrow pad
    double[][] padPoly(int i) {
        int a = 75, b = 38, w = 32, cx = padX, cy = padY;
        switch (i) {
            case 0:  return new double[][]{{cx, cx - w, cx + w}, {cy - a, cy - b, cy - b}};
            case 1:  return new double[][]{{cx, cx - w, cx + w}, {cy + a, cy + b, cy + b}};
            case 2:  return new double[][]{{cx - a, cx - b, cx - b}, {cy, cy - w, cy + w}};
            default: return new double[][]{{cx + a, cx + b, cx + b}, {cy, cy - w, cy + w}};
        }
    }

    void drawPad(GraphicsContext g) {
        int active = padDir >= 0 ? padDir : keyDir;
        for (int i = 0; i < 4; i++) {
            double[][] p = padPoly(i);
            g.setFill(i == active ? rgba(255, 255, 255, 230) : rgba(200, 200, 200, 170));
            g.fillPolygon(p[0], p[1], 3);
            g.setStroke(rgba(60, 60, 60, 200)); g.setLineWidth(2); g.strokePolygon(p[0], p[1], 3);
        }
    }

    int padHit(double mx, double my) {
        double dx = mx - padX, dy = my - padY;
        double dist = Math.hypot(dx, dy);
        if (dist < 25 || dist > 85) return -1;
        if (Math.abs(dx) > Math.abs(dy)) return dx < 0 ? 2 : 3;
        return dy < 0 ? 0 : 1;
    }

    // dialogue box
    void drawDialogue(GraphicsContext g) {
        int bx = 200, bh = 120, by = H - bh - 12, bw = W - bx - 20;
        g.setFill(rgba(40, 40, 40, 215)); g.fillRect(bx, by, bw, bh);
        g.setStroke(Color.WHITE); g.setLineWidth(3); g.strokeRect(bx, by, bw, bh);
        txt(g, talking.name + ":", bx + 18, by + 30, font(22), rgb(255, 220, 90), false, true);
        g.setStroke(rgba(255, 255, 255, 80)); g.setLineWidth(1); g.strokeLine(bx + 14, by + 42, bx + bw - 14, by + 42);
        txt(g, talking.lines[dlgIdx], bx + 18, by + 72, font(20), Color.WHITE, false, true);
        txt(g, "PRESS [SPACE] OR CLICK TO CONTINUE >", bx + bw - 14, by + bh - 12, font(13),
                rgb(200, 200, 200), TextAlignment.RIGHT, false);
    }

    void drawWin(GraphicsContext g) {
        g.setFill(rgba(0, 0, 0, 170)); g.fillRect(0, 0, W, H);
        txt(g, "YOU ESCAPED!", W / 2, H / 2 - 20, font(72), rgb(255, 220, 90), true, true);
        txt(g, "ENERGY COLLECTED: " + energy + " / " + totalEnergy, W / 2, H / 2 + 30, font(26), Color.WHITE, true, true);
        txt(g, "NEXT LEVEL STARTING...  [ENTER] TO SKIP", W / 2, H / 2 + 75, font(18), Color.LIGHTGRAY, true, true);
    }

    // pixel sprites
    // Player: blond hair, one eye, light-blue shirt with a stripe, peach arms, navy pants, black shoes
    static final String[] PLAYER = {
        "..yyyyyy..",
        ".yyyyyyyy.",
        ".sssssess.",
        ".ssssssss.",
        "..ssssss..",
        "slllllllls",
        "slddddddls",
        "slllllllls",
        ".llllllll.",
        "..nnnnnn..",
        "..nnnnnn..",
        "..kkkkkk.."};
    static final String[] GIRL = {
        "..yyyy..", ".yyyyyy.", ".ssssss.", ".sesses.", "..ssss..",
        ".pppppp.", "pppppppp", "pppppppp", ".ss..ss.", ".ss..ss."};
    static final String[] SCARE = {
        "...hh...", "..hhhh..", "hhhhhhhh", "..ssss..", "..sess..",
        "aaaaaaaa", ".aaaaaa.", "..aaaa..", "...ww...", "...ww...", "...ww..."};

    Color pal(char c) {
        switch (c) {
            case 'g': return rgb(40, 200, 90);
            case 's': return rgb(255, 205, 160);
            case 'e': return rgb(30, 30, 60);
            case 'b': return rgb(100, 70, 200);
            case 'o': return rgb(235, 110, 40);
            case 'y': return rgb(250, 215, 70);
            case 'h': return rgb(230, 170, 60);
            case 'a': return rgb(150, 140, 130);
            case 'p': return rgb(235, 110, 170);
            case 'w': return rgb(150, 100, 50);
            case 'l': return rgb(125, 205, 225);   // light-blue shirt
            case 'd': return rgb(60, 160, 190);    // shirt stripe
            case 'n': return rgb(50, 45, 75);      // navy pants
            case 'k': return rgb(25, 22, 35);      // black shoes
            default: return null;
        }
    }

    void sprite(GraphicsContext g, String[] s, int x, int y, int sc) {
        for (int r = 0; r < s.length; r++) for (int c = 0; c < s[r].length(); c++) {
            Color col = pal(s[r].charAt(c));
            if (col != null) { g.setFill(col); g.fillRect(x + c * sc, y + r * sc, sc, sc); }
        }
    }

    // input
    @Override public void keyPressed(KeyEvent e) {
        KeyCode k = e.getCode();
        if (intro.keyPressed(k)) return;
        if (mid != null && mid.keyPressed(k)) return;
        if (state == State.WIN) {
            if (k == KeyCode.ENTER && System.currentTimeMillis() - winAt > 400) finish();
            return;
        }
        if (talking != null) {
            if (k == KeyCode.SPACE || k == KeyCode.ENTER) advanceDialogue();
            return;
        }
        if (k == KeyCode.UP) keyDir = 0;
        else if (k == KeyCode.DOWN) keyDir = 1;
        else if (k == KeyCode.LEFT) keyDir = 2;
        else if (k == KeyCode.RIGHT) keyDir = 3;
    }

    @Override public void keyReleased(KeyEvent e) {
        KeyCode k = e.getCode();
        intro.keyReleased(k);
        if (mid != null) mid.keyReleased(k);
        int d = -1;
        if (k == KeyCode.UP) d = 0; else if (k == KeyCode.DOWN) d = 1;
        else if (k == KeyCode.LEFT) d = 2; else if (k == KeyCode.RIGHT) d = 3;
        if (d == keyDir) keyDir = -1;
    }

    void mousePressed(double mx, double my) {           // canvas coordinates = game coordinates
        if (intro.open) {
            intro.next();
        } else if (mid != null && mid.open) {
            mid.next();
        } else if (state == State.WIN) {
            if (System.currentTimeMillis() - winAt > 400) finish();
        } else if (talking != null) {
            advanceDialogue();
        } else {
            padDir = padHit(mx, my);
        }
    }
}
