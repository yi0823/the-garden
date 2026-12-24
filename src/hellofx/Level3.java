package hellofx;

import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.RotateTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.effect.BlurType;
import javafx.scene.effect.DropShadow;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Polyline;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.StrokeType;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;
import javafx.util.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import static hellofx.Main.H;
import static hellofx.Main.W;

/**
 * Level 3 - dodge the trucks, collect energy and the key, then open the door.
 *     布局 Layout : StackPane / Pane / BorderPane / VBox（界面和 HUD / screen and HUD）
 *     形状 Shapes : Rectangle / Circle / Ellipse / Polygon / Arc / Line（平台、门、卡车、人物 / platforms, door, truck, player）
 *     图片 Images : ImageView（能量、钥匙 / energy and key）
 *     效果 Effects: DropShadow / GaussianBlur（阴影、发光、远景模糊 / shadows, glow, blurred hills）
 *     动画 Anim.  : TranslateTransition / RotateTransition / ScaleTransition / FadeTransition
 *     控件 Controls: Label / ProgressBar（HUD / HUD）
 *   游戏逻辑（物理、碰撞、触发区）和关卡数据与之前完全一样。
 *   Game logic (physics, collisions, trigger zones) and level data are unchanged.
 *
 * 操作 / Controls：
 *   ← → / A D 移动 move，空格 / ↑ / W 跳跃 jump，↓ / S 下蹲 crouch，
 *   Enter 进门 enter the door，R 重新开始 restart，T 显示触发区和卡车路线 show trigger zones & truck lanes.
 *
 * 两条路线 / Two routes：
 *   路线 A（右下阶梯）：从起点一路向右爬，直达门所在的平台。
 *   Route A (lower-right stairs): climb from the start straight to the door platform.
 *   路线 B（中间）：起点台阶 -> 钥匙平台（拿钥匙），再跳到路线 A 上到门口。
 *   Route B (middle): start steps -> key platform (get the key), then hop onto route A to the door.
 *   另外左侧有一小段能量支线。 / There is also a small energy side-branch on the left.
 *
 * All level data is in the CONFIG section. Platforms use tiles (1 tile = 40 px, screen 32 x 18 tiles);
 * energy / key / door / trigger zones / truck lanes use pixel coordinates (screen 1280 x 720).
 */
class Level3 implements Level {

    // =====================================================================
    //                              CONFIG
    // =====================================================================
    static final double W = 1280, H = 720;
    static final double T = 40;                       // 1 格 = 40 像素 / 1 tile = 40 px

    /* Base truck speed (px/s), medium. */
    static final double TRUCK_BASE_SPEED = 340;
    /* Truck speed multiplier once more than 50% energy is collected. */
    static final double BOOST_MULT = 2.0;
    /* Must all energy be collected to open the door? false = key only. */
    static final boolean REQUIRE_ALL_ENERGY = false;
    static final String FONT = "Arial";               // fallback if the pixel font file is missing

    // ---- Pixel font ---- (loaded by the shared Assets class; Arial is used if the file is missing)
    static final double PIXEL_SCALE = 0.6;            // Press Start 2P is very wide, so sizes are scaled down

    // ---- Player ----
    static final double PLAYER_W = 28, PLAYER_H = 48, CROUCH_H = 28;   // standing 28x48, crouching 28x28
    static final double MOVE_SPEED = 190, CROUCH_SPEED = 80;    // slower speed = more room to react
    static final double JUMP_V = 640, GRAVITY = 1800;  // max jump height ~113 px (~2.8 tiles)

    // ---- 卡车 / Truck ----
    static final double TRUCK_HIT_HALF_W = 46, TRUCK_HIT_HALF_H = 24;   // hit box (wide when driving sideways, tall when vertical); lower than the player so it can be jumped over

    /**
     * Platforms (tile coordinates): x, y, w, h
     * Step height difference is at most 2 tiles (80 px) and gaps at most 1 tile, so every platform can be
     * jumped to, with enough headroom above.
     */
    static final double[][] PLATFORMS = {
            {0, 16, 32, 2},  // ground, climbing up to the right
            {4, 15, 2, 1}, {6, 14, 2, 2}, {8, 13, 3, 3}, {12, 12, 2, 1},
            // key platform (screen center, end of route B)
            {14, 10, 3, 1},
            // route A: ground to door (+2 tiles per step, 1-tile gaps)
            {17, 14, 2, 2}, {20, 12, 2, 1}, {23, 10, 2, 1}, {26, 8, 2, 1},
            // door platform
            {28, 6, 4, 1},
            // left energy branch (jump up-left from the highest start step)
            {4, 11, 2, 1}, {1, 9, 2, 1}
    };

    /**
     * 【能量团位置 —— 在这里单独设置】 {x, y}，像素坐标，圆心位置。
     * [Energy positions - set them here] {x, y} in pixels, circle center.
     * 想增减、移动能量，只改这个列表；总数自动统计。
     * Edit only this list to add / remove / move energy; the total is counted automatically.
     * 能量悬在平台上方约 90px：站着走过不会碰到，要跳起来才能吃到，所以玩家可以选择不去收集。
     * Energy floats ~90 px above platforms: walking past does not pick it up, you must jump,
     * so the player can choose to skip it.
     */
    static final double[][] ENERGY = {
            {200, 350},   // 左侧支线 / left branch
            {80, 270},
            {385, 430},   // 起点台阶 / start steps
            {520, 390},
            {575, 310},   // 钥匙平台上方 / above the key platform
            {665, 310},
            {720, 470},   // 路线 A / route A
            {840, 390},
            {960, 310},
            {1080, 230}
    };

    /** 钥匙（像素坐标，画面正中央的平台上方）。 / Key position (pixels), above the center platform. */
    static final double[] KEY_POS = {620, 372};
    /** 门： x, y, w, h（像素），站在最后一级台阶上。 / Door: x, y, w, h (pixels), standing on the last platform. */
    static final double[] DOOR = {1190, 150, 50, 90};
    /** 玩家出生点（脚底中心，像素）。 / Player spawn (bottom-center of the feet, pixels). */
    static final double[] SPAWN = {60, 640};

    /**
     * 卡车路线（按触发顺序 1~6），像素坐标： / Truck lanes (1-6), pixel coordinates:
     * {起点x, 起点y, 终点x, 终点y,   触发区x, 触发区y, 触发区w, 触发区h}
     * {startX, startY, endX, endY,   zoneX, zoneY, zoneW, zoneH}
     * 路线是单向直线，起点和终点会自动延伸到屏幕外。 / Lanes are one-way straight lines, extended off-screen automatically.
     * 玩家走进触发区 -> 同序号卡车出发；离开后再进入会再次触发。
     * Entering a trigger zone sends out the truck with the same number; leaving and re-entering fires it again.
     */
    static final double[][] LANES = {
            {0, 612, 1280, 612,     130, 500, 200, 140},   // 1 ground, left->right, jump over it
            {0, 520, 700, 120,      150, 380, 100, 70},    // 2 diagonal, lower-left->upper-right, sweeps the left branch
            {1280, 346, 0, 346,     440, 380, 140, 100},   // 3 右->左，高度在钥匙平台头部，蹲下躲 / right->left at head height on the key platform: crouch
            {780, 0, 980, 720,      800, 420, 80, 60},     // 4 陡斜线，上->右下，路线 A 中段 / steep diagonal, top->lower-right, middle of route A
            {0, 290, 1280, 290,     920, 350, 80, 50},     // 5 左->右，横扫路线 A 高处，跳过 / left->right across the high part of route A, jump over
            {1140, 0, 1140, 720,    1040, 260, 80, 60}     // 6 竖线，上->下，门前 / vertical, top->bottom, in front of the door
    };

    // =====================================================================//
    //                        Game logic (unchanged)                        //
    // =====================================================================//
    record Rect(double x, double y, double w, double h) {
        boolean hit(double ox, double oy, double ow, double oh) {
            return x < ox + ow && x + w > ox && y < oy + oh && y + h > oy;
        }
    }

    static class Lane {
        final int no;
        final double sx, sy, len, ux, uy;
        final Rect zone;
        boolean active, inside;
        double dist, cx, cy;

        Lane(int no, double[] d) {
            this.no = no;
            double dx = d[2] - d[0], dy = d[3] - d[1], l = Math.hypot(dx, dy);
            ux = dx / l;
            uy = dy / l;
            double pad = 200;                       // 延伸到屏幕外 / extend off-screen
            sx = d[0] - ux * pad;
            sy = d[1] - uy * pad;
            len = l + 2 * pad;
            zone = new Rect(d[4], d[5], d[6], d[7]);
        }

        void fire() { active = true; dist = 0; update(0, 0); }

        void update(double dt, double speed) {
            if (active) {
                dist += speed * dt;
                if (dist >= len) active = false;
            }
            cx = sx + ux * dist;
            cy = sy + uy * dist;
        }
    }

    enum State { PLAYING, WON }

    /** Endless animations (clouds, sparkles, bobbing); stopped in end() when the level is left. */
    static final List<Animation> anims = new ArrayList<>();
    static void run(Animation a) { a.play(); anims.add(a); }

    final List<Rect> platforms = new ArrayList<>();
    final List<double[]> speckles = new ArrayList<>();
    final List<Lane> lanes = new ArrayList<>();
    // Trucks: lane 1 still starts when the player walks into its zone; lanes 2-6 start at random once the level
    // has begun, whatever the zones say. At most MAX_TRUCKS trucks are on the screen at the same time.
    static final int MAX_TRUCKS = 3;
    final Random truckRnd = new Random();
    double spawnCd;                // seconds until the next random truck may start
    int lastLane = -1;             // lane number of the last random truck
    int want = 2;                  // how many trucks the game tries to keep on the screen (2 or 3, re-drawn after each start)
    final Set<KeyCode> keys = new HashSet<>();

    boolean[] got;
    int collected;
    boolean hasKey;
    Rect door;

    double px, py, vx, vy;
    boolean onGround, crouching, facingRight = true;
    double coyote, jumpBuf, invuln, hitMsg, doorMsg, time;
    boolean debug, enterPressed;
    State state = State.PLAYING;

    double ph() { return crouching ? CROUCH_H : PLAYER_H; }

    // =====================================================================
    //                       Scene-graph nodes
    // =====================================================================
    Image imgEnergy, imgKey;

    StackPane gameRoot; // 1280 x 720 game screen
    Pane world; // game world (absolute coordinates)
    Group debugLayer;
    Rectangle debugPlayerBox;

    DoorView doorView;
    PlayerView playerView;
    final List<TruckView> truckViews = new ArrayList<>();
    final List<ItemView> energyViews = new ArrayList<>();
    ItemView keyView;
    Text doorPrompt;

    final Dialogue intro = Script.stage3();
    final Canvas introLayer = new Canvas(W, H);

    Label m1, m2, energyPct, collectedLabel, boostLabel, msgLabel;   // m1 / m2 = the two missions (top-left)
    ProgressBar energyBar;
    StackPane winLayer;
    VBox winPanel;
    boolean winShown;

    // =====================================================================
    final Runnable onDone;
    AnimationTimer timer;
    boolean done;
    double winTime;

    Level3(Runnable onDone) {
        this.onDone = onDone;
        instance = this;          // the ItemView factories need the loaded images
        anims.clear();
        imgEnergy = loadImage("energy.png");
        imgKey = loadImage("key.png");

        for (double[] p : PLATFORMS) platforms.add(new Rect(p[0] * T, p[1] * T, p[2] * T, p[3] * T));
        Random rnd = new Random(7);
        for (Rect r : platforms) {
            int n = (int) (r.w() * r.h() / 500);
            for (int i = 0; i < n; i++) {
                speckles.add(new double[]{r.x() + 3 + rnd.nextDouble() * (r.w() - 6),
                        r.y() + 12 + rnd.nextDouble() * Math.max(1, r.h() - 14), rnd.nextInt(3)});
            }
        }
        for (int i = 0; i < LANES.length; i++) lanes.add(new Lane(i + 1, LANES[i]));
        door = new Rect(DOOR[0], DOOR[1], DOOR[2], DOOR[3]);

        // ---- 布局：StackPane(root) > StackPane(gameRoot) > [world, hud, winLayer] ----
        world = buildWorld();
        BorderPane hud = buildHud();
        winLayer = buildWinLayer();

        introLayer.setOnMousePressed(e -> { intro.next(); drawIntro(); });
        gameRoot = new StackPane(world, hud, winLayer, introLayer);
        gameRoot.setPrefSize(W, H);
        gameRoot.setMinSize(W, H);
        gameRoot.setMaxSize(W, H);
        gameRoot.setClip(new Rectangle(W, H));                // 屏幕外的卡车不画出来 / hide off-screen trucks

        restart();
    }

    @Override public Node view() { return gameRoot; }
    @Override public double[] doorCenter() { return new double[]{DOOR[0] + DOOR[2] / 2, DOOR[1] + DOOR[3] / 2}; }

    @Override public void begin() {
        timer = new AnimationTimer() {
            long last = 0;
            double acc = 0;
            @Override
            public void handle(long now) {
                if (last == 0) { last = now; return; }
                double dt = Math.min((now - last) / 1e9, 0.05);
                last = now;
                acc += dt;
                final double step = 1.0 / 120;
                while (acc >= step) { update(step); acc -= step; }
                sync();                                       // 把逻辑状态同步到节点 / push logic state into the nodes
                drawIntro();
            }
        };
        timer.start();
    }

    @Override public void end() {
        if (timer != null) timer.stop();
        for (Animation a : anims) a.stop();                    // clouds, sparkles, bobbing items ...
        anims.clear();
    }

    void drawIntro() {
        GraphicsContext g = introLayer.getGraphicsContext2D();
        g.clearRect(0, 0, W, H);
        intro.draw(g);
        introLayer.setVisible(intro.open);
    }

    @Override public void keyPressed(KeyEvent e) {
        KeyCode c = e.getCode();
        if (intro.keyPressed(c)) return;
        if (c == KeyCode.R) { restart(); return; }
        if (c == KeyCode.T) { debug = !debug; return; }
        if (c == KeyCode.ENTER) {
            if (state == State.WON) {                          // level clear screen: Enter = continue
                if (winShown && time - winTime > 0.6) finish();
                return;
            }
            enterPressed = true;
            return;
        }
        if (!keys.contains(c) && isJump(c)) jumpBuf = 0.12;
        keys.add(c);
    }

    @Override public void keyReleased(KeyEvent e) {
        intro.keyReleased(e.getCode());
        keys.remove(e.getCode());
        if (isJump(e.getCode()) && vy < -200) vy *= 0.55;   // 松开提前结束跳跃 / release early = shorter jump
    }

    /** Level finished: hand over to the launcher (only once). */
    void finish() {
        if (done) return;
        done = true;
        onDone.run();
    }

    static boolean isJump(KeyCode c) {
        return c == KeyCode.SPACE || c == KeyCode.UP || c == KeyCode.W;
    }

    Image loadImage(String name) {
        return Assets.image(name, false);
    }

    void restart() {
        state = State.PLAYING;
        done = false;
        got = new boolean[ENERGY.length];
        collected = 0;
        hasKey = false;
        for (Lane l : lanes) { l.active = false; l.inside = false; l.dist = 0; }
        spawnCd = 1.5;                                   // a short quiet moment before the first random truck
        want = 2;
        Progress.total[2] = ENERGY.length;
        Progress.got[2] = 0;
        respawn();
        invuln = 0; hitMsg = 0; doorMsg = 0; enterPressed = false;
        // 节点复位 / reset the nodes
        for (ItemView v : energyViews) v.reset();
        if (keyView != null) keyView.reset();
        winShown = false;
        if (winLayer != null) winLayer.setVisible(false);
    }

    void respawn() {
        crouching = false;
        px = SPAWN[0] - PLAYER_W / 2;
        py = SPAWN[1] - PLAYER_H;
        vx = vy = 0;
        onGround = false;
    }

    // =====================================================================
    /** More than 50% of ALL the energy of the game (Level 1 until now): trucks are twice as fast, already when the level starts. */
    boolean boosted() { return Progress.boosted(); }

    boolean canOpenDoor() { return hasKey && (!REQUIRE_ALL_ENERGY || collected == ENERGY.length); }

    boolean blocked(double x, double y, double w, double h) {
        for (Rect p : platforms) if (p.hit(x, y, w, h)) return true;
        return false;
    }

    void update(double dt) {
        time += dt;
        if (intro.open || state != State.PLAYING) return;

        hitMsg = Math.max(0, hitMsg - dt);
        doorMsg = Math.max(0, doorMsg - dt);
        invuln = Math.max(0, invuln - dt);

        // ---- 下蹲 / 站起 / Crouch / stand up ----
        boolean wantCrouch = keys.contains(KeyCode.DOWN) || keys.contains(KeyCode.S);
        if (wantCrouch && onGround && !crouching) {
            crouching = true;
            py += PLAYER_H - CROUCH_H;                       // 脚底不动，头降低 / feet stay, head lowers
        } else if (!wantCrouch && crouching) {
            double diff = PLAYER_H - CROUCH_H;
            if (!blocked(px, py - diff, PLAYER_W, PLAYER_H)) {   // 头顶有空间才能站起来 / only stand up if there is room above
                crouching = false;
                py -= diff;
            }
        }

        // ---- 左右移动 / Horizontal movement ----
        int dir = 0;
        if (keys.contains(KeyCode.LEFT) || keys.contains(KeyCode.A)) dir--;
        if (keys.contains(KeyCode.RIGHT) || keys.contains(KeyCode.D)) dir++;
        if (dir != 0) facingRight = dir > 0;
        vx = dir * (crouching ? CROUCH_SPEED : MOVE_SPEED);

        coyote = onGround ? 0.10 : Math.max(0, coyote - dt);
        jumpBuf = Math.max(0, jumpBuf - dt);
        if (jumpBuf > 0 && coyote > 0 && !crouching) {
            vy = -JUMP_V;
            jumpBuf = 0;
            coyote = 0;
        }
        vy = Math.min(vy + GRAVITY * dt, 1400);

        double h = ph();
        px += vx * dt;
        for (Rect p : platforms) {
            if (p.hit(px, py, PLAYER_W, h)) {
                if (vx > 0) px = p.x() - PLAYER_W;
                else if (vx < 0) px = p.x() + p.w();
            }
        }
        px = Math.max(0, Math.min(W - PLAYER_W, px));

        py += vy * dt;
        onGround = false;
        for (Rect p : platforms) {
            if (p.hit(px, py, PLAYER_W, h)) {
                if (vy > 0) { py = p.y() - h; onGround = true; }
                else if (vy < 0) py = p.y() + p.h();
                vy = 0;
            }
        }
        if (py > H + 200) respawn();

        // ---- 卡车 / Trucks ----
        h = ph();
        double speed = TRUCK_BASE_SPEED * (boosted() ? BOOST_MULT : 1.0);
        int running = 0;
        for (Lane l : lanes) if (l.active) running++;

        Lane first = lanes.get(0);                       // lane 1: starts when the player walks into its zone (if there is room)
        boolean in0 = first.zone.hit(px, py, PLAYER_W, h);
        if (in0 && !first.inside && !first.active && running < MAX_TRUCKS) { first.fire(); running++; }
        first.inside = in0;

        spawnCd -= dt;                                   // lanes 2-6: random, the zones are ignored
        if (spawnCd <= 0) {
            if (running < want) {
                List<Lane> idle = new ArrayList<>();
                for (int i = 1; i < lanes.size(); i++) if (!lanes.get(i).active) idle.add(lanes.get(i));
                if (idle.size() > 1) idle.removeIf(l -> l.no == lastLane);   // not the same lane twice in a row
                if (!idle.isEmpty()) {
                    Lane pick = idle.get(truckRnd.nextInt(idle.size()));
                    pick.fire();
                    lastLane = pick.no;
                    running++;
                    want = 2 + truckRnd.nextInt(2);      // next time keep 2 or 3 trucks on the screen
                }
            }
            spawnCd = 0.4 + truckRnd.nextDouble() * 0.9;
        }

        for (Lane l : lanes) {
            l.update(dt, speed);
            if (l.active && invuln <= 0 && hitByTruck(l)) {
                respawn();                               // 撞到：回起点，能量和钥匙保留 / hit: back to start, energy and key are kept
                invuln = 1.5;
                hitMsg = 1.5;
            }
        }

        // ---- 收集 / Collecting ----
        h = ph();
        double pcx = px + PLAYER_W / 2, pcy = py + h / 2;
        for (int i = 0; i < ENERGY.length; i++) {
            if (!got[i] && Math.hypot(pcx - ENERGY[i][0], pcy - ENERGY[i][1]) < 30) {
                got[i] = true;
                collected++;
                Progress.got[2] = collected;
            }
        }
        if (!hasKey && Math.hypot(pcx - KEY_POS[0], pcy - KEY_POS[1]) < 42) hasKey = true;

        // ---- 开门：站在门前按 Enter 才会进门 / Door: stand in front and press Enter ----
        if (enterPressed) {
            enterPressed = false;
            if (nearDoor()) {
                if (canOpenDoor()) state = State.WON;
                else doorMsg = 1.5;
            }
        }
    }

    /** 玩家是否站在门前（范围向两边放宽一点）。 / Is the player at the door? (range widened a little) */
    boolean nearDoor() {
        return door.hit(px - 10, py, PLAYER_W + 20, ph());
    }

    boolean hitByTruck(Lane l) {
        double m = 3, h = ph();                              // 玩家碰撞盒四周缩 3px，略宽容 / player box shrunk by 3 px, a bit forgiving
        // 碰撞盒跟着车头方向变 / the hit box follows the truck's heading (wide sideways, tall vertically)
        double hw = Math.abs(l.ux) * TRUCK_HIT_HALF_W + Math.abs(l.uy) * TRUCK_HIT_HALF_H;
        double hh = Math.abs(l.ux) * TRUCK_HIT_HALF_H + Math.abs(l.uy) * TRUCK_HIT_HALF_W;
        return l.cx - hw < px + PLAYER_W - m && l.cx + hw > px + m
                && l.cy - hh < py + h - m && l.cy + hh > py + m;
    }

    // =====================================================================
    //                    小工具：创建形状 / Shape helpers
    // =====================================================================
    static LinearGradient vGrad(Color top, Color bottom) {
        return new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE, new Stop(0, top), new Stop(1, bottom));
    }

    /** 圆角矩形 / rounded rectangle. */
    static Rectangle rect(double x, double y, double w, double h, double arc, Paint fill) {
        Rectangle r = new Rectangle(x, y, w, h);
        r.setArcWidth(arc);
        r.setArcHeight(arc);
        r.setFill(fill);
        return r;
    }

    /** 用外接矩形描述的椭圆 / ellipse described by its bounding box. */
    static Ellipse oval(double x, double y, double w, double h, Paint fill) {
        Ellipse e = new Ellipse(x + w / 2, y + h / 2, w / 2, h / 2);
        e.setFill(fill);
        return e;
    }

    static Circle circle(double cx, double cy, double r, Paint fill) {
        Circle c = new Circle(cx, cy, r);
        c.setFill(fill);
        return c;
    }

    static Polygon poly(Paint fill, double... pts) {
        Polygon p = new Polygon(pts);
        p.setFill(fill);
        return p;
    }

    /** 清晰的"硬阴影"（模糊半径 0）/ crisp hard shadow (blur radius 0). */
    static DropShadow hardShadow(Color c, double dx, double dy) {
        DropShadow d = new DropShadow(BlurType.GAUSSIAN, c, 0, 0, dx, dy);
        return d;
    }

    static Font font(double size) {
        Font f = Assets.pixel(Math.round(size * PIXEL_SCALE));
        return f != null ? f : Font.font(FONT, FontWeight.BOLD, size);
    }

    // =====================================================================
    //                           世界：背景 / 平台 / 门 ...
    //                           World: background / platforms / door ...
    // =====================================================================
    Pane buildWorld() {
        Pane w = new Pane();
        w.setPrefSize(W, H);

        Group bg = buildBackground();
        Group clouds = buildClouds();                          // 云会慢慢飘，所以单独一层 / clouds drift, so they get their own layer
        Group bushes = buildBushes();
        Group plats = buildPlatforms();
        doorView = new DoorView();

        Group items = new Group();
        for (int i = 0; i < ENERGY.length; i++) {
            ItemView v = ItemView.energy(ENERGY[i][0], ENERGY[i][1], i);
            energyViews.add(v);
            items.getChildren().add(v.root);
        }
        keyView = ItemView.key(KEY_POS[0], KEY_POS[1]);
        items.getChildren().add(keyView.root);

        Group trucks = new Group();
        for (Lane l : lanes) {
            TruckView tv = new TruckView();
            truckViews.add(tv);
            trucks.getChildren().add(tv.node);
        }

        playerView = new PlayerView();

        debugLayer = buildDebug();

        doorPrompt = new Text();
        doorPrompt.setFont(font(20));
        doorPrompt.setEffect(hardShadow(Color.web("#2A1A4A"), 2, 2));
        doorPrompt.setVisible(false);

        w.getChildren().addAll(bg, clouds, bushes, plats, doorView.root, items, trucks,
                playerView.root, debugLayer, doorPrompt);
        return w;
    }

    /** 背景：天空渐变 + 远山 / Background: sky gradient + hills. */
    Group buildBackground() {
        Rectangle sky = new Rectangle(W, H);
        sky.setFill(vGrad(Color.web("#3E8FEA"), Color.web("#B2DAFB")));

        double gy = 16 * T;                                            // 地面高度 / ground line
        Polygon hills = new Polygon();
        int n = (int) (W / 8) + 2;
        for (int i = 0; i < n; i++) {
            double x = i * 8;
            hills.getPoints().addAll(x, gy - (60 + 36 * Math.sin(x * 0.011) + 20 * Math.sin(x * 0.027 + 1)));
        }
        hills.getPoints().addAll((n - 1) * 8.0, gy, 0.0, gy);
        hills.setFill(Color.web("#7FC8A9"));
        hills.setEffect(new GaussianBlur(1.5));                        // 远景轻微模糊 / slight blur for depth

        Group g = new Group(sky, hills);
        g.setCache(true);
        return g;
    }

    /** 云：圆角矩形 + 两个椭圆；用 TranslateTransition 慢慢飘。 / Clouds drift with TranslateTransition. */
    Group buildClouds() {
        Group all = new Group();
        double[][] pos = {{1000, 60}, {290, 130}, {820, 220}, {60, 300}};
        for (int i = 0; i < pos.length; i++) {
            Group c = new Group(
                    rect(0, 20, 80, 22, 22, Color.web("#D4E9FB")),     // 阴影 / shadow
                    rect(0, 14, 80, 24, 24, Color.WHITE),
                    oval(10, 2, 36, 32, Color.WHITE),
                    oval(32, 8, 38, 28, Color.WHITE));
            c.setLayoutX(pos[i][0]);
            c.setLayoutY(pos[i][1]);
            TranslateTransition drift = new TranslateTransition(Duration.seconds(30 + i * 7), c);
            drift.setByX(i % 2 == 0 ? -70 : 70);
            drift.setAutoReverse(true);
            drift.setCycleCount(Animation.INDEFINITE);
            drift.setInterpolator(Interpolator.EASE_BOTH);
            run(drift);
            all.getChildren().add(c);
        }
        return all;
    }

    /** 灌木：几个椭圆 + 粉色小花。 / Bushes: ovals + pink flowers. */
    Group buildBushes() {
        Group all = new Group();
        double gy = 16 * T;
        for (double x : new double[]{16, 456, 856, 1156}) {
            Group b = new Group(
                    oval(x, gy - 30, 60, 36, Color.web("#1F6B4E")),
                    oval(x + 30, gy - 44, 58, 50, Color.web("#1F6B4E")),
                    oval(x + 64, gy - 28, 52, 34, Color.web("#1F6B4E")),
                    oval(x + 22, gy - 34, 22, 12, Color.web("#2F8F63")),   // 高光 / highlights
                    oval(x + 54, gy - 38, 20, 12, Color.web("#2F8F63")),
                    circle(x + 15.5, gy - 10.5, 3.5, Color.web("#F28BC0")), // 花 / flowers
                    circle(x + 85.5, gy - 12.5, 3.5, Color.web("#F28BC0")));
            all.getChildren().add(b);
        }
        return all;
    }

    /** 平台：泥土渐变 Rectangle + 颗粒 Ellipse + 草 Rectangle/Polygon，整层加一个 DropShadow。
     *  Platforms: gradient Rectangles + speckle Ellipses + grass Rectangles/Polygons, one DropShadow for the layer. */
    Group buildPlatforms() {
        Group layer = new Group();
        for (Rect r : platforms) {                                     // 泥土 / dirt
            Rectangle body = rect(r.x(), r.y(), r.w(), r.h(), 8, vGrad(Color.web("#C98A4B"), Color.web("#9C6130")));
            body.setStroke(Color.web("#7A4A22"));
            body.setStrokeWidth(2);
            body.setStrokeType(StrokeType.INSIDE);                     // 边框画在里面 / outline drawn inside
            layer.getChildren().add(body);
        }
        for (double[] sp : speckles) {                                 // 颗粒 / speckles
            Color c = sp[2] == 0 ? Color.web("#8A5226") : sp[2] == 1 ? Color.web("#C98A4B") : Color.web("#9C6130");
            layer.getChildren().add(oval(sp[0], sp[1], 5, 4, c));
        }
        for (Rect r : platforms) {                                     // 草 / grass
            layer.getChildren().add(rect(r.x(), r.y(), r.w(), 10, 8, Color.web("#4E9A2F")));
            layer.getChildren().add(rect(r.x() + 2, r.y() + 1, r.w() - 4, 4, 4, Color.web("#7ED957")));
            for (double x = r.x() + 6; x < r.x() + r.w() - 10; x += 16)   // 垂下的草尖 / hanging grass tips
                layer.getChildren().add(poly(Color.web("#4E9A2F"), x, r.y() + 8, x + 8, r.y() + 8, x + 4, r.y() + 16));
        }
        layer.setEffect(new DropShadow(BlurType.GAUSSIAN, Color.rgb(0, 0, 0, 0.28), 6, 0, 0, 4));
        layer.setCache(true);
        return layer;
    }

    // =====================================================================
    //                              门 / Door
    // =====================================================================
    /** 拱形门：Arc + Rectangle；锁（Arc + Rectangle + Circle）和门把手（Circle）。
     *  Arched door built from Arc + Rectangle; padlock (Arc + Rectangle + Circle) and knob (Circle). */
    class DoorView {
        final Group root = new Group();
        final Arc leafArc;
        final Rectangle leafRect, panel1, panel2;
        final Group lock;
        final Circle knob;
        boolean open;

        DoorView() {
            double x = door.x(), y = door.y(), w = door.w(), h = door.h();
            double cx = x + w / 2, cy = y + h / 2, r = w / 2;
            Color frame = Color.web("#2A1A4A");

            Arc frameArc = new Arc(cx, y + r, r + 5, r + 5, 0, 180);   // 门框 / frame
            frameArc.setType(ArcType.ROUND);
            frameArc.setFill(frame);
            Rectangle frameRect = new Rectangle(x - 5, y + r, w + 10, h - r);
            frameRect.setFill(frame);

            leafArc = new Arc(cx, y + r, r, r, 0, 180);                // 门板 / door leaf
            leafArc.setType(ArcType.ROUND);
            leafRect = new Rectangle(x, y + r, w, h - r);
            panel1 = rect(x + 8, y + r + 2, w - 16, 22, 6, null);      // 两块嵌板 / inset panels
            panel2 = rect(x + 8, y + r + 30, w - 16, 22, 6, null);

            Arc shackle = new Arc(cx, cy - 13, 7, 9, 0, 180);          // 锁梁 / shackle
            shackle.setType(ArcType.OPEN);
            shackle.setFill(null);
            shackle.setStroke(Color.web("#B7791F"));
            shackle.setStrokeWidth(3);
            lock = new Group(shackle,
                    rect(cx - 10, cy - 10, 20, 16, 4, Color.web("#F2B01E")),   // 锁身 / lock body
                    circle(cx, cy - 3, 2, Color.web("#5A3400")));              // 锁孔 / keyhole
            knob = circle(x + w - 10.5, cy + 3.5, 3.5, Color.web("#FFD34D"));

            root.getChildren().addAll(frameArc, frameRect, leafArc, leafRect, panel1, panel2, lock, knob);
            apply(false);
        }

        void apply(boolean open) {
            this.open = open;
            Paint leaf = open ? Color.web("#B9A2FF") : Color.web("#6B4FA0");
            Paint panel = open ? Color.web("#8C70DC") : Color.web("#573E86");
            leafArc.setFill(leaf);
            leafRect.setFill(leaf);
            panel1.setFill(panel);
            panel2.setFill(panel);
            lock.setVisible(!open);
            knob.setVisible(open);
            // 解锁后发出金色光晕 / golden glow once unlocked
            root.setEffect(open ? new DropShadow(BlurType.GAUSSIAN, Color.web("#FFD34D", 0.9), 22, 0.35, 0, 0) : null);
        }
    }

    // =====================================================================
    //                    能量 / 钥匙（ImageView + 闪光）
    //                    Energy / key (ImageView + sparkles)
    // =====================================================================
    /** 四角星 Polygon，半径 r。 / 4-point star Polygon of radius r. */
    static Polygon star(double r, Paint fill) {
        double s = r * 0.28;
        return poly(fill, 0, -r, s, -s, r, 0, s, s, 0, r, -s, s, -r, 0, -s, -s);
    }

    /** 绕着物体转的闪光：Group 用 RotateTransition 转，每颗星用 ScaleTransition 一闪一闪。
     *  Orbiting sparkles: the Group spins (RotateTransition), each star pulses (ScaleTransition). */
    static Group sparkleRing(double radius, Color a, Color b) {
        Group ring = new Group();
        for (int i = 0; i < 4; i++) {
            Polygon s = star(6, i % 2 == 0 ? a : b);
            double ang = i * Math.PI / 2;
            s.setTranslateX(Math.cos(ang) * radius);
            s.setTranslateY(Math.sin(ang) * radius * 0.85);
            ScaleTransition pulse = new ScaleTransition(Duration.millis(450 + i * 110), s);
            pulse.setFromX(0.5); pulse.setFromY(0.5);
            pulse.setToX(1.3);   pulse.setToY(1.3);
            pulse.setAutoReverse(true);
            pulse.setCycleCount(Animation.INDEFINITE);
            run(pulse);
            ring.getChildren().add(s);
        }
        RotateTransition spin = new RotateTransition(Duration.seconds(3.1), ring);
        spin.setByAngle(360);
        spin.setInterpolator(Interpolator.LINEAR);
        spin.setCycleCount(Animation.INDEFINITE);
        run(spin);
        return ring;
    }

    /** 一个可拾取的物体（能量或钥匙）。 / A collectible (energy or key). */
    static class ItemView {
        final Group root = new Group();      // 固定在关卡坐标上 / fixed at the level position
        final Group bob = new Group();       // 上下浮动 / bobs up and down
        Animation pop;

        void reset() {
            if (pop != null) pop.stop();
            root.setVisible(true);
            root.setOpacity(1);
            root.setScaleX(1);
            root.setScaleY(1);
        }

        /** 被拾取：放大 + 淡出。 / Picked up: grow + fade out. */
        void collect() {
            if (!root.isVisible() || pop != null && pop.getStatus() == Animation.Status.RUNNING) return;
            ScaleTransition st = new ScaleTransition(Duration.millis(260), root);
            st.setToX(1.9);
            st.setToY(1.9);
            FadeTransition ft = new FadeTransition(Duration.millis(260), root);
            ft.setToValue(0);
            ParallelTransition pt = new ParallelTransition(st, ft);
            pt.setOnFinished(e -> root.setVisible(false));
            pop = pt;
            pt.play();
        }

        void startBob(double delaySeconds) {
            TranslateTransition t = new TranslateTransition(Duration.millis(1050), bob);
            t.setFromY(-4);
            t.setToY(4);
            t.setAutoReverse(true);
            t.setCycleCount(Animation.INDEFINITE);
            t.setInterpolator(Interpolator.EASE_BOTH);
            run(t);
            t.jumpTo(Duration.seconds(delaySeconds));
        }

        /** 能量：有图用 ImageView（紫色光晕），没图就用形状拼发光球。 */
        static ItemView energy(double cx, double cy, int index) {
            ItemView v = new ItemView();
            v.root.setLayoutX(cx);
            v.root.setLayoutY(cy);
            Level3 m = instance;
            if (m.imgEnergy != null) {
                v.bob.getChildren().add(pixelImage(m.imgEnergy, 3,
                        new DropShadow(BlurType.GAUSSIAN, Color.web("#C084FC", 0.85), 16, 0.35, 0, 0)));
            } else {
                Circle orb = circle(0, 0, 16, new RadialGradient(0, 0, -5, -6, 20, false, CycleMethod.NO_CYCLE,
                        new Stop(0, Color.WHITE), new Stop(0.4, Color.web("#C4A8FF")), new Stop(1, Color.web("#7C3AED"))));
                v.bob.getChildren().addAll(
                        circle(0, 0, 26, Color.web("#8B5CF6", 0.25)),          // 光晕 / halo
                        orb,
                        poly(Color.WHITE, 3, -11, -6, 2, -1, 2, -4, 11, 6, -3, 1, -3));   // 闪电 / bolt
            }
            v.bob.getChildren().add(sparkleRing(30, Color.WHITE, Color.web("#7CE8F0")));
            v.root.getChildren().add(v.bob);
            v.startBob(index * 0.3);
            return v;
        }

        /** 钥匙：有图用 ImageView（金色光晕），没图就用形状拼钥匙。 */
        static ItemView key(double cx, double cy) {
            ItemView v = new ItemView();
            v.root.setLayoutX(cx);
            v.root.setLayoutY(cy);
            Level3 m = instance;
            if (m.imgKey != null) {
                v.bob.getChildren().add(pixelImage(m.imgKey, 3,
                        new DropShadow(BlurType.GAUSSIAN, Color.web("#FFD34D", 0.9), 16, 0.35, 0, 0)));
            } else {
                Color gold = Color.web("#F2B01E");
                Circle ring = circle(-10, 0, 8, null);                          // 钥匙环 / ring
                ring.setStroke(gold);
                ring.setStrokeWidth(5);
                v.bob.getChildren().addAll(ring,
                        rect(-3, -3, 26, 6, 3, gold),                           // 钥匙杆 / shaft
                        rect(13, 3, 4, 8, 0, gold),                             // 齿 / teeth
                        rect(20, 3, 4, 6, 0, gold));
            }
            v.bob.getChildren().add(sparkleRing(40, Color.web("#FFF3C9"), Color.web("#FFD34D")));
            v.root.getChildren().add(v.bob);
            v.bob.setScaleX(0.5);
            v.bob.setScaleY(0.5);
            v.startBob(0);
            return v;
        }

        /** 像素图：放大 3 倍且不平滑 -> 保持像素风。 / Pixel art: scaled 3x with smoothing off. */
        static ImageView pixelImage(Image img, int scale, DropShadow glow) {
            ImageView iv = new ImageView(img);
            iv.setSmooth(false);
            iv.setFitWidth(img.getWidth() * scale);
            iv.setFitHeight(img.getHeight() * scale);
            iv.setX(-img.getWidth() * scale / 2);
            iv.setY(-img.getHeight() * scale / 2);
            iv.setEffect(glow);
            return iv;
        }
    }

    static Level3 instance;      // ItemView 的静态工厂要用到图片 / the static factories need the loaded images

    // =====================================================================
    //                              卡车 / Truck
    // =====================================================================
    /** 卡车：一个 Group，里面是 Rectangle / Polygon / Circle。车头朝右，中心在原点，约 112 x 56。
     *  行驶时用 Translate + Rotate + Scale 三个变换摆好朝向；向左开时上下翻转，保证车轮朝下。
     *  Truck: a Group of Rectangles / Polygons / Circles, head to the right, centered at the origin (~112 x 56).
     *  Heading is set with Translate + Rotate + Scale; when driving left it is flipped vertically so the wheels stay down. */
    static class TruckView {
        final Group node = new Group();
        final Translate pos = new Translate();
        final Rotate rot = new Rotate();
        final Scale flip = new Scale(1, 1);

        TruckView() {
            Color outline = Color.web("#2B2B33"), red = Color.web("#D8282D");

            Rectangle chassis = rect(-56, 14, 112, 6, 0, outline);                       // 底盘 / chassis
            Rectangle box = rect(-56, -28, 76, 44, 6, Color.web("#F7F7F7"));             // 白色货箱 / white cargo box
            Rectangle shade = rect(-54, 9, 72, 6, 0, Color.web("#C4CAD3"));              // 货箱阴影 / box shade
            Rectangle stripe = rect(-56, -8, 76, 10, 0, red);                            // 红色条纹 / red stripe
            Rectangle boxEdge = rect(-56, -28, 76, 44, 6, null);                         // 货箱描边 / box outline
            boxEdge.setStroke(outline);
            boxEdge.setStrokeWidth(2);

            Polygon cab = poly(red, 22, -10, 40, -10, 54, 2, 56, 6, 56, 16, 22, 16);      // 红色车头 / red cab
            cab.setStroke(outline);
            cab.setStrokeWidth(2);
            Polygon window = poly(Color.web("#9FDDF5"), 27, -6, 39, -6, 47, 2, 27, 2);    // 车窗 / window
            Rectangle light = rect(51, 7, 5, 5, 0, Color.web("#FFD34D"));                // 车灯 / headlight

            node.getChildren().addAll(chassis, box, shade, stripe, boxEdge, cab, window, light);
            for (double wx : new double[]{-38, -14, 38}) {                               // 车轮 / wheels
                node.getChildren().addAll(circle(wx, 21, 9, Color.web("#1B1B1F")),
                        circle(wx, 21, 4, Color.web("#B8BCC4")));
            }
            node.setEffect(new DropShadow(BlurType.GAUSSIAN, Color.rgb(0, 0, 0, 0.35), 8, 0, 0, 5));
            node.getTransforms().setAll(pos, rot, flip);       // 先缩放，再旋转，最后平移 / scale, then rotate, then translate
            node.setVisible(false);
        }

        void place(double cx, double cy, double ux, double uy) {
            pos.setX(cx);
            pos.setY(cy);
            rot.setAngle(Math.toDegrees(Math.atan2(uy, ux)));  // 行驶方向角度 / travel angle
            flip.setY(ux < -0.01 ? -1 : 1);
        }
    }

    // =====================================================================
    //                    玩家：用形状拼出来的小人
    //                    Player: a little character built from shapes
    // =====================================================================
    /** 原点在头顶中心，向左走时用 Scale 水平翻转。站立 48 高，下蹲 28 高。
     *  Origin is the top-center of the head; mirrored with Scale when facing left. 48 tall standing, 28 crouching. */
    static class PlayerView {
        final Group root = new Group();
        final Translate pos = new Translate();
        final Scale mirror = new Scale(1, 1);
        final ImageView iv = new ImageView();         // the same pixel figure as in every level (Sprites)

        PlayerView() {
            iv.setSmooth(false);
            root.getChildren().add(iv);
            root.setEffect(new DropShadow(BlurType.GAUSSIAN, Color.rgb(0, 0, 0, 0.3), 5, 0, 0, 3));
            root.getTransforms().setAll(pos, mirror);
            pose(false, true, false, false);
        }

        /** 根据状态摆姿势：下蹲 / 跳起 / 走路 / 站立。 / Strike a pose: crouch / jump / walk / stand. */
        void pose(boolean crouching, boolean onGround, boolean walking, boolean step) {
            int f = !onGround ? Sprites.AIR : walking ? (step ? Sprites.WALK_A : Sprites.WALK_B) : Sprites.STAND;
            iv.setImage(Sprites.player(f));
            iv.setFitWidth(32);
            iv.setX(-16);
            if (crouching) { iv.setFitHeight(28); iv.setY(0); }
            else { iv.setFitHeight(44); iv.setY(4); }
        }

        void place(double x, double y, boolean facingRight) {
            pos.setX(x);
            pos.setY(y);
            mirror.setX(facingRight ? 1 : -1);
        }
    }

    // =====================================================================
    //                          调试层 / Debug layer
    // =====================================================================
    Group buildDebug() {
        Group g = new Group();
        for (Lane l : lanes) {
            Rectangle z = new Rectangle(l.zone.x(), l.zone.y(), l.zone.w(), l.zone.h());
            z.setFill(Color.web("#378ADD", 0.22));
            z.setStroke(Color.web("#185FA5"));
            z.setStrokeWidth(2);
            Line path = new Line(l.sx, l.sy, l.sx + l.ux * l.len, l.sy + l.uy * l.len);
            path.setStroke(Color.web("#D9480F", 0.8));
            path.setStrokeWidth(2);
            path.getStrokeDashArray().addAll(10.0, 8.0);
            Text no = new Text(l.zone.x() + 4, l.zone.y() + 20, String.valueOf(l.no));
            no.setFont(font(20));
            no.setFill(Color.web("#185FA5"));
            g.getChildren().addAll(z, path, no);
        }
        debugPlayerBox = new Rectangle(PLAYER_W, PLAYER_H);                // 玩家碰撞盒 / player hit box
        debugPlayerBox.setFill(null);
        debugPlayerBox.setStroke(Color.RED);
        g.getChildren().add(debugPlayerBox);
        g.setVisible(false);
        return g;
    }

    // =====================================================================
    //                    HUD：布局容器 + 控件
    //                    HUD: layout containers + controls
    // =====================================================================
    static final String PANEL_BLUE =
            "-fx-background-color:#2E8FD3;-fx-background-radius:16;-fx-border-color:#16406E;-fx-border-width:3;-fx-border-radius:16;";
    static final String PANEL_PURPLE =
            "-fx-background-color:#F3E8FF;-fx-background-radius:16;-fx-border-color:#4B2A91;-fx-border-width:3;-fx-border-radius:16;";

    static Label label(double size, Color color) {
        Label l = new Label();
        l.setFont(font(size));
        l.setTextFill(color);
        return l;
    }

    /** A game-style HUD frame around some content: dark glass with cut corners, neon edge and glow, scan lines,
     *  bright corner brackets and a blinking LED. Same look as Hud.techPanel of the canvas levels. */
    StackPane techPanel(Node content, double w, double h) {
        double c = 12;
        Polygon body = new Polygon(c, 0, w - c, 0, w, c, w, h - c, w - c, h, c, h, 0, h - c, 0, c);
        body.setFill(Color.rgb(8, 20, 40, 0.86));
        body.setStroke(Color.web("#27E0FF"));
        body.setStrokeWidth(2);
        body.setEffect(new DropShadow(BlurType.GAUSSIAN, Color.web("#27E0FF", 0.55), 12, 0.2, 0, 0));
        Group scan = new Group();
        for (double y = 6; y < h - 3; y += 4) {
            Line ln = new Line(8, y, w - 8, y);
            ln.setStroke(Color.rgb(39, 224, 255, 0.08));
            scan.getChildren().add(ln);
        }
        Polyline tl = new Polyline(0, c + 10, 0, c, c, 0, c + 16, 0);
        Polyline br = new Polyline(w, h - c - 10, w, h - c, w - c, h, w - c - 16, h);
        for (Polyline p : new Polyline[]{tl, br}) {
            p.setStroke(Color.web("#9BF3FF"));
            p.setStrokeWidth(3);
            p.setFill(null);
        }
        Circle led = new Circle(w - 18, 11, 4, Color.web("#5CFF9D"));
        FadeTransition blink = new FadeTransition(Duration.millis(650), led);
        blink.setFromValue(1);
        blink.setToValue(0.2);
        blink.setAutoReverse(true);
        blink.setCycleCount(Animation.INDEFINITE);
        run(blink);

        Pane frame = new Pane(body, scan, tl, br, led);
        frame.setPrefSize(w, h);
        frame.setMouseTransparent(true);
        StackPane panel = new StackPane(frame, content);
        StackPane.setAlignment(content, Pos.CENTER);
        panel.setPrefSize(w, h);
        panel.setMinSize(w, h);
        panel.setMaxSize(w, h);
        return panel;
    }

    /** BorderPane：上方 = 左（标题）/ 右（能量面板），中间 = 提示文字，下方 = 操作说明。
     *  BorderPane: top = left (title) / right (energy panel), center = messages, bottom = controls hint. */
    BorderPane buildHud() {
        // ---- 左上：标题 + 两个任务 / Top-left: title + the two missions ----
        Label title = new Label("LEVEL 3");
        title.setFont(Assets.hasPixel() ? font(48) : Font.font("Courier New", FontWeight.BOLD, 48));
        title.setTextFill(Color.WHITE);
        title.setEffect(hardShadow(Color.web("#1B4F8A"), 4, 4));

        m1 = label(20, Color.web("#D6F6FF"));
        m2 = label(20, Color.web("#D6F6FF"));
        VBox missionText = new VBox(16, m1, m2);                  // the two boxes have the same size, the text is in the middle
        missionText.setAlignment(Pos.CENTER);
        StackPane missions = techPanel(missionText, 480, 96);
        VBox left = new VBox(10, title, missions);
        left.setAlignment(Pos.TOP_LEFT);

        // ---- 右上：整个游戏的能量百分比（在数量上方）+ 进度条 + 数量 ----
        // Top-right: energy of the WHOLE game (Level 1 until now): % above the bar, then the count
        energyPct = label(21, Color.web("#7DEBFF"));
        energyBar = new ProgressBar(0);
        energyBar.setPrefSize(340, 14);
        energyBar.setFocusTraversable(false);
        energyBar.setStyle("-fx-accent:#35E0FF;-fx-control-inner-background:#12304A;-fx-text-box-border:#27E0FF;");
        collectedLabel = label(19, Color.web("#A9DFF0"));
        VBox energyText = new VBox(11, energyPct, energyBar, collectedLabel);
        energyText.setAlignment(Pos.CENTER);
        StackPane energyPanel = techPanel(energyText, 480, 96);
        boostLabel = label(18, Color.web("#D9480F"));
        boostLabel.setText("Trucks are speeding up!");
        boostLabel.setEffect(hardShadow(Color.WHITE, 1, 1));
        VBox right = new VBox(8, energyPanel, boostLabel);
        right.setAlignment(Pos.TOP_RIGHT);

        BorderPane top = new BorderPane();
        top.setLeft(left);
        top.setRight(right);
        top.setPadding(new Insets(14, 16, 0, 20));

        // ---- 中间提示 / Center messages ----
        msgLabel = label(34, Color.WHITE);
        msgLabel.setVisible(false);
        StackPane center = new StackPane(msgLabel);
        center.setAlignment(Pos.TOP_CENTER);
        center.setPadding(new Insets(190, 0, 0, 0));

        // ---- 下方操作说明 / Bottom controls hint ----
        Label hint = label(14, Color.WHITE);
        hint.setText("A/D or Left/Right: Move    Space/W/Up: Jump    S/Down: Crouch    Enter: Enter door    R: Restart    T: Show zones");
        hint.setEffect(hardShadow(Color.rgb(0, 0, 0, 0.6), 1, 1));
        BorderPane.setAlignment(hint, Pos.CENTER);
        BorderPane.setMargin(hint, new Insets(0, 0, 6, 0));

        BorderPane hud = new BorderPane();
        hud.setTop(top);
        hud.setCenter(center);
        hud.setBottom(hint);
        hud.setMouseTransparent(true);                         // HUD 不挡键盘/鼠标 / HUD never intercepts input
        return hud;
    }

    /** 过关界面：半透明遮罩 StackPane + VBox 面板。 / Win screen: translucent StackPane + VBox panel. */
    StackPane buildWinLayer() {
        Label clear = new Label("LEVEL CLEAR!");
        clear.setFont(font(64));
        clear.setTextFill(Color.web("#FFD34D"));
        clear.setEffect(hardShadow(Color.web("#16406E"), 3, 3));
        clear.setMinWidth(Region.USE_PREF_SIZE);
        Label info = label(26, Color.WHITE);
        info.setId("winInfo");
        info.setMinWidth(Region.USE_PREF_SIZE);
        Label again = label(22, Color.web("#D6ECFF"));
        again.setText("Press ENTER to proceed next");
        again.setMinWidth(Region.USE_PREF_SIZE);
        winPanel = new VBox(12, clear, info, again);
        winPanel.setAlignment(Pos.CENTER);
        winPanel.setPrefSize(760, 220);
        winPanel.setMaxSize(760, 220);
        winPanel.setStyle(PANEL_BLUE);
        winPanel.setEffect(new DropShadow(BlurType.GAUSSIAN, Color.rgb(0, 0, 0, 0.5), 18, 0, 0, 8));

        StackPane layer = new StackPane(winPanel);
        layer.setStyle("-fx-background-color: rgba(0,0,0,0.55);");
        layer.setAlignment(Pos.CENTER);
        layer.setVisible(false);
        return layer;
    }

    // =====================================================================
    //          每帧同步：逻辑状态 -> 节点（只改属性，不重画）
    //          Per-frame sync: logic state -> nodes (only properties change, nothing is redrawn)
    // =====================================================================
    void setText(Label l, String s) { if (!s.equals(l.getText())) l.setText(s); }

    void sync() {
        // ---- 玩家 / Player ----
        boolean blink = invuln > 0 && ((int) (time * 14)) % 2 == 0; // 无敌闪烁 / invulnerability blink
        playerView.root.setVisible(!blink);
        boolean walking = Math.abs(vx) > 1 && onGround;
        playerView.pose(crouching, onGround, walking, ((int) (time * 8)) % 2 == 0);
        playerView.place(px + PLAYER_W / 2, py, facingRight);

        // ---- 卡车 / Trucks ----
        for (int i = 0; i < lanes.size(); i++) {
            Lane l = lanes.get(i);
            TruckView tv = truckViews.get(i);
            tv.node.setVisible(l.active);
            if (l.active) tv.place(l.cx, l.cy, l.ux, l.uy);
        }

        // ---- 门 / Door ----
        boolean open = canOpenDoor();
        if (open != doorView.open) doorView.apply(open);
        if (nearDoor()) {
            doorPrompt.setText(open ? "Press ENTER" : "Locked - find the key");
            doorPrompt.setFill(open ? Color.web("#FFD34D") : Color.WHITE);
            // 放在门的左边（右上角面板在门上方，放上面会被挡住）/ left of the door, so the HUD panel never covers it
            doorPrompt.setX(door.x() - 16 - doorPrompt.getLayoutBounds().getWidth());
            doorPrompt.setY(door.y() + door.h() / 2);
            doorPrompt.setVisible(true);
        } else {
            doorPrompt.setVisible(false);
        }

        // ---- 能量 / 钥匙 / Energy and key ----
        for (int i = 0; i < energyViews.size(); i++) if (got[i]) energyViews.get(i).collect();
        if (hasKey) keyView.collect();

        // ---- 调试层 / Debug layer ----
        debugLayer.setVisible(debug);
        if (debug) {
            debugPlayerBox.setX(px);
            debugPlayerBox.setY(py);
            debugPlayerBox.setHeight(ph());
        }

        syncHud();
    }

    void syncHud() {
        int total = ENERGY.length;

        // missions (this level) and total energy (whole game)
        boolean m1Done = collected >= total;
        setText(m1, (m1Done ? "[X] " : "[  ] ") + "MISSION 1: COLLECT ENERGY " + collected + "/" + total);
        m1.setTextFill(m1Done ? Color.web("#7CFFB2") : Color.web("#D6F6FF"));
        setText(m2, (hasKey ? "[X] " : "[  ] ") + "MISSION 2: FIND THE KEY");
        m2.setTextFill(hasKey ? Color.web("#7CFFB2") : Color.web("#D6F6FF"));
        int allGot = Progress.gotAll(), allTotal = Progress.totalAll();
        setText(energyPct, "TOTAL ENERGY " + Progress.pct() + "%");
        energyBar.setProgress(allTotal == 0 ? 0 : (double) allGot / allTotal);
        setText(collectedLabel, "Collected: " + allGot + " / " + allTotal);
        boostLabel.setVisible(boosted());

        if (hitMsg > 0) {
            setText(msgLabel, "Hit by a truck! Back to the start");
            msgLabel.setTextFill(Color.web("#FF6B35"));
            msgLabel.setEffect(hardShadow(Color.web("#7A1F00"), 2, 2));
            msgLabel.setOpacity(Math.min(1, hitMsg * 3));          // 最后一小段时间淡出 / fades out at the end
            msgLabel.setVisible(true);
        } else if (doorMsg > 0) {
            setText(msgLabel, hasKey ? "Collect more energy first" : "You need the key to open the door");
            msgLabel.setTextFill(Color.web("#4B2A91"));
            msgLabel.setEffect(hardShadow(Color.WHITE, 2, 2));
            msgLabel.setOpacity(Math.min(1, doorMsg * 3));
            msgLabel.setVisible(true);
        } else {
            msgLabel.setVisible(false);
        }

        if (state == State.WON && !winShown) {                     // 过关：弹出面板 / win: pop the panel in
            winShown = true;
            winTime = time;
            ((Label) winPanel.lookup("#winInfo")).setText("Energy " + collected + " / " + total + "  (" + (total == 0 ? 0 : Math.round(100.0 * collected / total)) + "%)");
            winLayer.setOpacity(0);
            winPanel.setScaleX(0.6);
            winPanel.setScaleY(0.6);
            winLayer.setVisible(true);
            FadeTransition fade = new FadeTransition(Duration.millis(300), winLayer);
            fade.setToValue(1);
            ScaleTransition pop = new ScaleTransition(Duration.millis(300), winPanel);
            pop.setToX(1);
            pop.setToY(1);
            pop.setInterpolator(Interpolator.EASE_OUT);
            new ParallelTransition(fade, pop).play();
        }
    }
}
