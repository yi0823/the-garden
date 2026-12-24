package hellofx;

import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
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
import javafx.util.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static hellofx.Main.H;
import static hellofx.Main.W;

// =====================================================================
//   LEVEL 2 - memory cards
//   INTRO (click START) -> PREVIEW (all cards face up, 10 s) -> SHUFFLE -> PLAY (flip two, match = removed)
//   -> DONE (click the door once the key pair is matched).
//   Deck: 2 keys + 10 energy + 8 suit cards (4 kinds x 2) = 10 pairs (any 2 energy cards count as a pair).
//   Images go in an "assets" folder (or the classpath): card_back.png, card_front.png, deco1-4.png, background.png ...
// =====================================================================
class Level2 implements Level {

    // ---------- 第 1 部分：常量 ----------
    static final int W = 1280, H = 720;
    static final int GW = W;                                        // 游戏区宽度
    static final int COLS = 5, ROWS = 4, CARDS = COLS * ROWS;      // 20 张牌 = 10 对
    static final int CW = 81, CH = 110, GAP = 14;                   // 一张牌占的格子（含点击范围）
    static final double S = CH / 170.0;                             // 牌相对原来大尺寸设计的缩放比例（钥匙、energy 按它缩小）
    static final int BX = (GW - (COLS * CW + (COLS - 1) * GAP)) / 2; // 牌盘左边距（水平居中）
    static final int BY = 115;                                      // 牌盘上边距
    static final int SPRITE = 104;                                  // 牌的图片画成 104x104（像素画 64x64 放大）
    static final int DOOR_W = 50, DOOR_H = 90, DOOR_X = (GW - DOOR_W) / 2, DOOR_Y = 10;   // 和第 3 关的门一样大

    static final double PREVIEW_SEC = 10;    // 记忆时间（秒）
    static final double SHUFFLE_SEC = 5;     // 洗牌动画时长（秒）：所有牌同时滑到新位置，数字越大越慢
    static final int MISMATCH_MS = 1000;     // 配错后两张牌停留多久（毫秒）

    static final int START_X = (W - 260) / 2, START_Y = 602, START_W = 260, START_H = 50;   // START 按钮：底部居中
    static final double GROUND_Y = 700;                             // 玩家脚底的高度（背景图下方的草地上）
    static final double PLAYER_SPEED = 190;                         // 玩家左右移动速度（像素/秒），和第 3 关一样
    static int energyCards() { int n = 0; for (int k : DECK) if (k == ENERGY) n++; return n; }   // how many energy cards (for Progress)
    static final int KEY = 0, ENERGY = 1;      // 牌的种类：0=钥匙 1=energy 2..5=四种花色牌(deco1..deco4)
    static final int[] DECK = {KEY, KEY, ENERGY, ENERGY, ENERGY, ENERGY, ENERGY, ENERGY, ENERGY, ENERGY, ENERGY, ENERGY,
                                 2, 2, 3, 3, 4, 4, 5, 5};   // 2 钥匙 + 10 energy + 4 种花色各 2 张

    // ---------- 第 2 部分：图片（文件缺失 -> null -> 用简单图形代替）----------
    static Image load(String name, boolean warn) { return Assets.image(name, warn); }
    static final Image BACK = load("card_back.png", true), FRONT = load("card_front.png", true);
    static final Image ENERGY_IMG = load("energy.png", false);
    static final Image[] DECO = {load("deco1.png", true), load("deco2.png", true), load("deco3.png", true), load("deco4.png", true)};
    static final Image BG = load("background.png", false);          // 背景图：assets/background.png（整张画面，16:9）

    // Pixel font (PressStart2P-Regular.ttf) comes from the shared Assets loader; falls back to Arial.
    static Font px(int s) {
        int n = Math.max(8, Math.round(s * 0.6f / 8f) * 8);    // size in multiples of 8 so the pixel font stays crisp
        Font f = Assets.pixel(n);
        return f != null ? f : Font.font("Arial", FontWeight.BOLD, n);
    }

    // ---------- 第 3 部分：游戏状态 ----------
    enum Phase { INTRO, PREVIEW, SHUFFLE, PLAY, DONE }
    Phase phase;
    long t0;                       // 当前阶段的开始时间（纳秒）
    int[] kind = new int[CARDS];   // 每张牌是什么（0..3）
    int[] to = new int[CARDS];     // 牌现在所在的格子
    boolean[] up = new boolean[CARDS];     // 是否正面朝上
    boolean[] gone = new boolean[CARDS];   // 配对成功后是否已消除
    int first = -1, second = -1;   // 这一回合翻开的两张牌（最多两张）
    boolean locked;                // 配错的两张牌显示期间为 true（不能再点）
    boolean doorOpen;              // 钥匙那一对已找到 = 门已打开
    int pairsLeft;
    int[] from = new int[CARDS];   // 洗牌前所在的格子
    double u;                      // 洗牌进度 0..1
    String msg = "";

    // 玩家（可左右移动，以后会加可互动的 NPC）
    double plX = 120;                                       // 玩家中心的横坐标
    boolean facingRight = true, walking;
    final Set<KeyCode> held = new HashSet<>();              // 目前按住的键
    long lastNow;                                           // 上一帧的时间（算移动距离用）

    Canvas canvas = new Canvas(W, H);

    final Dialogue intro = Script.stage2();

    // ---------- 第 4 部分：启动 / 新开一局 ----------
    final Runnable onDone;
    final StackPane view = new StackPane(canvas);
    AnimationTimer timer;
    boolean done;

    Level2(Runnable onDone) {
        this.onDone = onDone;
        view.setMinSize(W, H); view.setPrefSize(W, H); view.setMaxSize(W, H);
        canvas.setOnMouseClicked(e -> click(e.getX(), e.getY()));
        newGame();
    }

    @Override public Node view() { return view; }
    @Override public double[] doorCenter() { return new double[]{DOOR_X + DOOR_W / 2.0, DOOR_Y + DOOR_H / 2.0}; }

    @Override public void begin() {
        timer = new AnimationTimer() {
            @Override public void handle(long now) { update(now); draw(); }
        };
        timer.start();
    }

    @Override public void end() { if (timer != null) timer.stop(); }

    @Override public void keyPressed(KeyEvent e) {
        if (intro.keyPressed(e.getCode())) return;
        held.add(e.getCode());
        if (e.getCode() == KeyCode.ENTER && phase == Phase.DONE && (System.nanoTime() - t0) / 1e9 > 0.4) finish();
    }

    @Override public void keyReleased(KeyEvent e) { intro.keyReleased(e.getCode()); held.remove(e.getCode()); }

    /** Level finished: hand over to the next level (only once). */
    void finish() {
        if (done) return;
        done = true;
        onDone.run();
    }

    void newGame() {
        List<Integer> deck = new ArrayList<>();
        for (int k : DECK) deck.add(k);
        Collections.shuffle(deck);
        for (int i = 0; i < CARDS; i++) {
            kind[i] = deck.get(i);
            to[i] = i;
            up[i] = false;         // 点 START 之前全部盖着；预览阶段才全部翻开
            gone[i] = false;
        }
        first = second = -1;
        locked = false;
        doorOpen = false;
        pairsLeft = CARDS / 2;
        msg = "";
        Progress.total[1] = energyCards();
        Progress.got[1] = 0;
        phase = Phase.INTRO;       // 先停在 INTRO，点 START 才开始预览
    }

    // ---------- 第 5 部分：阶段切换（每一帧都运行）----------
    void update(long now) {
        movePlayer(now);
        double t = (now - t0) / 1e9;
        if (phase == Phase.DONE) { if (t >= 2.5) finish(); return; }   // clear screen shown, then next level
        if (phase == Phase.PREVIEW && t >= PREVIEW_SEC) {
            List<Integer> slots = new ArrayList<>();       // 给每张牌分配一个新的随机格子
            for (int k = 0; k < CARDS; k++) slots.add(k);
            boolean moved;
            do {                                           // 保证每张牌都真的换了位置，没有原地不动的
                Collections.shuffle(slots);
                moved = true;
                for (int i = 0; i < CARDS; i++) if (slots.get(i) == to[i]) moved = false;
            } while (!moved);
            for (int i = 0; i < CARDS; i++) { from[i] = to[i]; to[i] = slots.get(i); up[i] = false; }
            phase = Phase.SHUFFLE;
            t0 = now;
        } else if (phase == Phase.SHUFFLE) {
            u = t / SHUFFLE_SEC;
            if (u >= 1) { phase = Phase.PLAY; msg = "Flip two cards!"; }
        }
    }

    /** 玩家左右移动：← → 或 A D；每帧按经过的时间算距离，帧率不同速度也一样 */
    void movePlayer(long now) {
        double dt = lastNow == 0 ? 0 : Math.min((now - lastNow) / 1e9, 0.05);
        lastNow = now;
        int dir = 0;
        if (held.contains(KeyCode.LEFT) || held.contains(KeyCode.A)) dir--;
        if (held.contains(KeyCode.RIGHT) || held.contains(KeyCode.D)) dir++;
        if (dir != 0) facingRight = dir > 0;
        walking = dir != 0;
        plX = Math.max(20, Math.min(W - 20, plX + dir * PLAYER_SPEED * dt));
    }

    // ---------- 第 6 部分：鼠标点击 ----------
    void click(double x, double y) {
        if (intro.open) { intro.next(); return; }
        if (phase == Phase.DONE) { if ((System.nanoTime() - t0) / 1e9 > 0.4) finish(); return; }
        if (phase == Phase.INTRO) {
            if (x >= START_X && x <= START_X + START_W && y >= START_Y && y <= START_Y + START_H) {
                for (int i = 0; i < CARDS; i++) up[i] = true;   // 预览阶段：全部正面朝上
                phase = Phase.PREVIEW;
                t0 = System.nanoTime();
            }
            return;
        }
        // 点门（钥匙找到后才能点）
        if (doorOpen && x >= DOOR_X && x <= DOOR_X + DOOR_W && y >= DOOR_Y && y <= DOOR_Y + DOOR_H) {
            phase = Phase.DONE;
            msg = "Level 2 complete!";
            t0 = System.nanoTime();      // the clear screen lasts a few seconds, then the next level starts
            return;
        }
        if (phase != Phase.PLAY || locked) return;
        int c = cardAt(x, y);
        if (c < 0 || up[c]) return;
        up[c] = true;
        if (first < 0) { first = c; return; }
        second = c;
        if (kind[first] == kind[second]) {
            match();
        } else {
            locked = true;
            PauseTransition p = new PauseTransition(Duration.millis(MISMATCH_MS));
            p.setOnFinished(e -> { up[first] = false; up[second] = false; first = second = -1; locked = false; });
            p.play();
        }
    }

    /** 返回 (x, y) 位置上的那张牌的编号，没有牌则返回 -1 */
    int cardAt(double x, double y) {
        int col = (int) ((x - BX) / (CW + GAP)), row = (int) ((y - BY) / (CH + GAP));
        if (x < BX || y < BY || col >= COLS || row >= ROWS) return -1;
        if ((x - BX) % (CW + GAP) > CW || (y - BY) % (CH + GAP) > CH) return -1;   // 点在牌与牌的空隙里
        int slot = row * COLS + col;
        for (int i = 0; i < CARDS; i++) if (to[i] == slot && !gone[i]) return i;
        return -1;
    }

    /** 翻开的两张牌一样：消除它们，并更新提示文字 */
    void match() {
        int k = kind[first];
        gone[first] = gone[second] = true;
        first = second = -1;
        pairsLeft--;
        int energyGone = 0;
        for (int i = 0; i < CARDS; i++) if (kind[i] == ENERGY && gone[i]) energyGone++;
        Progress.got[1] = energyGone;       // matched energy cards = energy collected in this level
        if (k == KEY) { doorOpen = true; msg = "Key found! Door open."; }
        else if (pairsLeft == 0) msg = "All pairs found!";
        else msg = "Match! " + pairsLeft + " left.";
    }

    // ---------- 第 7 部分：绘图 ----------
    void draw() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.setImageSmoothing(false);
        // 背景：整张 background.png 铺满窗口；图片缺失时用纯色代替
        if (BG != null) g.drawImage(BG, 0, 0, W, H);
        else { g.setFill(Color.web("#4fd1b0")); g.fillRect(0, 0, W, H); }

        drawDoor(g, DOOR_X, DOOR_Y, DOOR_W, DOOR_H, doorOpen);

        drawHud(g);
        drawPlayer(g);

        // 画牌
        for (int i = 0; i < CARDS; i++) {
            if (gone[i]) continue;
            double[] p = pos(i);
            drawCard(g, i, p[0], p[1]);
        }
        if (phase == Phase.DONE) drawClear(g);
        intro.draw(g);
    }

    /** "Level clear" overlay shown between the door click and the next level. */
    void drawClear(GraphicsContext g) {
        int total = 0, got = 0;
        for (int k : DECK) if (k == ENERGY) total++;
        for (int i = 0; i < CARDS; i++) if (kind[i] == ENERGY && gone[i]) got++;
        g.setFill(Color.web("#000000", 0.67));
        g.fillRect(0, 0, W, H);
        g.setTextAlign(TextAlignment.CENTER);
        g.setFont(px(72));
        g.setFill(Color.web("#000000", 0.63));
        g.fillText("LEVEL 2 CLEAR!", W / 2.0 + 2, H / 2.0 - 18);
        g.setFill(Color.web("#FFDC5A"));
        g.fillText("LEVEL 2 CLEAR!", W / 2.0, H / 2.0 - 20);
        g.setFont(px(26));
        g.setFill(Color.WHITE);
        g.fillText("ENERGY COLLECTED: " + got + " / " + total, W / 2.0, H / 2.0 + 30);
        g.setFont(px(18));
        g.setFill(Color.LIGHTGRAY);
        g.fillText("NEXT LEVEL STARTING...  [ENTER] TO SKIP", W / 2.0, H / 2.0 + 75);
        g.setTextAlign(TextAlignment.LEFT);
    }

    /** 第 3 关的拱形门，用形状画：门框、门板、两块嵌板；没钥匙时有挂锁，有钥匙后换成门把手 + 金色光晕 */
    void drawDoor(GraphicsContext g, double x, double y, double w, double h, boolean open) {
        double cx = x + w / 2, cy = y + h / 2, r = w / 2;
        if (open) {                                                    // 找到钥匙后：金色光晕
            g.setFill(Color.web("#FFD34D", 0.25));
            g.fillRoundRect(x - 14, y - 14, w + 28, h + 28, 44, 44);
        }
        g.setFill(Color.web("#2A1A4A"));                               // 门框
        g.fillArc(cx - r - 5, y - 5, 2 * (r + 5), 2 * (r + 5), 0, 180, ArcType.ROUND);
        g.fillRect(x - 5, y + r, w + 10, h - r);
        g.setFill(Color.web(open ? "#B9A2FF" : "#6B4FA0"));            // 门板
        g.fillArc(cx - r, y, w, w, 0, 180, ArcType.ROUND);
        g.fillRect(x, y + r, w, h - r);
        g.setFill(Color.web(open ? "#8C70DC" : "#573E86"));            // 两块嵌板
        g.fillRoundRect(x + 8, y + r + 2, w - 16, 22, 6, 6);
        g.fillRoundRect(x + 8, y + r + 30, w - 16, 22, 6, 6);
        if (!open) {                                                   // 挂锁
            g.setStroke(Color.web("#B7791F"));
            g.setLineWidth(3);
            g.strokeArc(cx - 7, cy - 22, 14, 18, 0, 180, ArcType.OPEN);
            g.setFill(Color.web("#F2B01E"));
            g.fillRoundRect(cx - 10, cy - 10, 20, 16, 4, 4);
            g.setFill(Color.web("#5A3400"));
            g.fillOval(cx - 2, cy - 5, 4, 4);
        } else {                                                       // 门把手
            g.setFill(Color.web("#FFD34D"));
            g.fillOval(x + w - 14, cy, 7, 7);
        }
    }

    /** 第 3 关的金色钥匙（画在原点）：钥匙环、钥匙杆、两个齿、4 颗绕着转的闪光 */
    void drawKey(GraphicsContext g) {
        double time = System.nanoTime() / 1e9;
        Color gold = Color.web("#F2B01E");
        g.setStroke(gold);
        g.setLineWidth(5);
        g.strokeOval(-18, -8, 16, 16);                                 // 钥匙环
        g.setFill(gold);
        g.fillRoundRect(-3, -3, 26, 6, 6, 6);                          // 钥匙杆
        g.fillRect(13, 3, 4, 8);                                       // 齿
        g.fillRect(20, 3, 4, 6);
        for (int i = 0; i < 4; i++) {
            double ang = time * 2 + i * Math.PI / 2;
            g.setFill(i % 2 == 0 ? Color.web("#FFF3C9") : Color.web("#FFD34D"));
            star(g, 3 + Math.cos(ang) * 36, Math.sin(ang) * 30, 3 + 3 * Math.abs(Math.sin(time * 4 + i)));
        }
    }

    /** 玩家（第 3 关的小人，用形状拼成）：原点在头顶中心，向左走时水平翻转；走路时两条腿交替变长 */
    void drawPlayer(GraphicsContext g) {
        double time = System.nanoTime() / 1e9;
        boolean step = ((int) (time * 8)) % 2 == 0;
        g.save();
        g.translate(plX, GROUND_Y - 48);                               // 脚底落在地面上
        g.scale(facingRight ? 1 : -1, 1);
        g.setFill(Color.web("#000000", 0.25));                         // 脚下的影子
        g.fillOval(-14, 44, 28, 6);
        g.setImageSmoothing(false);                                    // the same player figure as in every level
        g.drawImage(Sprites.player(walking ? (step ? Sprites.WALK_A : Sprites.WALK_B) : Sprites.STAND), -16, 4);
        g.restore();
    }

    /** HUD：左上 LEVEL 2，底部 START 按钮 / 状态文字 */
    void drawHud(GraphicsContext g) {
        g.setFont(px(44));
        g.setFill(Color.web("#153B33"));                       // 阴影：让字在天空背景上更清楚
        g.fillText("LEVEL 2", 24, 56);
        g.setFill(Color.WHITE);
        g.fillText("LEVEL 2", 21, 53);

        // top-left: the two missions of this level, top-right: total energy of the whole game
        int energyGot = 0;
        for (int i = 0; i < CARDS; i++) if (kind[i] == ENERGY && gone[i]) energyGot++;
        Hud.missionPanel(g, 14, 61, energyGot, energyCards(), doorOpen);
        Hud.totalPanel(g, W - 14 - Hud.PW, 61);

        g.setTextAlign(TextAlignment.CENTER);
        if (phase == Phase.INTRO) {
            g.setFill(Color.web("#1F7A5A"));
            g.fillRoundRect(START_X, START_Y, START_W, START_H, 14, 14);
            g.setFill(Color.WHITE);
            g.setFont(px(36));
            g.fillText("START", W / 2.0, START_Y + 34);
        } else {
            String status = phase == Phase.PREVIEW ? "Memorise! " + (int) Math.ceil(PREVIEW_SEC - (System.nanoTime() - t0) / 1e9) + "s"
                    : phase == Phase.SHUFFLE ? "Shuffling..." : msg;
            g.setFont(px(26));
            g.setFill(Color.web("#153B33"));
            g.fillText(status, W / 2.0 + 2, 632);
            g.setFill(Color.web("#f5b700"));
            g.fillText(status, W / 2.0, 630);
        }
        g.setTextAlign(TextAlignment.LEFT);
    }

    /** 牌的中心位置：洗牌时每张牌从旧格子慢慢滑到新格子，路线向两侧弯一点，这样牌互相经过时不会重叠 */
    double[] pos(int i) {
        double ax = slotX(from[i]), ay = slotY(from[i]), bx = slotX(to[i]), by = slotY(to[i]);
        if (phase != Phase.SHUFFLE) return new double[]{bx, by};
        double k = u * u * (3 - 2 * u);                                  // 缓入缓出
        double dx = bx - ax, dy = by - ay, len = Math.max(1, Math.hypot(dx, dy));
        double bend = Math.sin(Math.PI * k) * (i % 2 == 0 ? 50 : -50);  // 侧向弯曲，相邻的牌方向相反
        return new double[]{ax + dx * k - dy / len * bend, ay + dy * k + dx / len * bend};
    }
    double slotX(int s) { return BX + (s % COLS) * (CW + GAP) + CW / 2.0; }
    double slotY(int s) { return BY + (s / COLS) * (CH + GAP) + CH / 2.0; }

    void drawCard(GraphicsContext g, int i, double cx, double cy) {
        double x = cx - SPRITE / 2.0, y = cy - SPRITE / 2.0;
        int k = kind[i];
        if (BACK == null || FRONT == null) { fallbackCard(g, i, cx, cy); return; }   // 图片找不到：用简单图形代替
        if (!up[i]) { img(g, BACK, x, y, SPRITE, SPRITE); return; }
        if (k >= 2) { img(g, DECO[k - 2], x, y, SPRITE, SPRITE); return; }   // 花色牌：这张图本身就是一整张牌
        img(g, FRONT, x, y, SPRITE, SPRITE);                                  // 钥匙 / energy：空白牌面 + 图案
        if (k == KEY) { g.save(); g.translate(cx - 4 * S, cy); g.scale(1.6 * S, 1.6 * S); drawKey(g); g.restore(); }   // 钥匙用形状画，和第 3 关一样
        else { g.save(); g.translate(cx, cy); g.scale(1.5 * S, 1.5 * S); energy(g, 0, 0); g.restore(); }   // energy 原本画得小，这里放大
    }

    /** 只在图片缺失时使用，保证游戏仍然能玩 */
    void fallbackCard(GraphicsContext g, int i, double cx, double cy) {
        g.setFill(up[i] ? Color.WHITE : Color.web("#3b5bdb"));
        g.fillRoundRect(cx - 34, cy - 48, 68, 97, 8, 8);
        if (up[i]) {
            g.setFill(Color.BLACK);
            g.setFont(px(14));
            g.fillText(new String[]{"KEY", "ENERGY", "A", "B", "C", "D"}[kind[i]], cx - 20, cy + 5);
        }
    }

    boolean img(GraphicsContext g, Image im, double x, double y, double w, double h) {
        if (im == null) return false;
        g.drawImage(im, x, y, w, h);
        return true;
    }

    /** energy：有 energy.png 就用图，没有就画发光的紫色球 + 白色闪电（来自组员的代码） */
    void energy(GraphicsContext g, double cx, double cy) {
        double time = System.nanoTime() / 1e9;
        if (ENERGY_IMG != null) g.drawImage(ENERGY_IMG, cx - 32, cy - 32, 64, 64);
        else {
            g.setFill(Color.web("#8B5CF6", 0.25));                                  // 光晕
            g.fillOval(cx - 26, cy - 26, 52, 52);
            g.setFill(new RadialGradient(0, 0, cx - 5, cy - 6, 20, false, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.WHITE), new Stop(0.4, Color.web("#C4A8FF")), new Stop(1, Color.web("#7C3AED"))));
            g.fillOval(cx - 16, cy - 16, 32, 32);
            g.setFill(Color.WHITE);                                                 // 闪电
            g.fillPolygon(new double[]{cx + 3, cx - 6, cx - 1, cx - 4, cx + 6, cx + 1},
                    new double[]{cy - 11, cy + 2, cy + 2, cy + 11, cy - 3, cy - 3}, 6);
        }
        for (int i = 0; i < 4; i++) {                                               // 绕着球转的 4 颗闪光
            double ang = time * 2 + i * Math.PI / 2;
            g.setFill(i % 2 == 0 ? Color.WHITE : Color.web("#7CE8F0"));
            star(g, cx + Math.cos(ang) * 30, cy + Math.sin(ang) * 26, 3 + 3 * Math.abs(Math.sin(time * 4 + i)));
        }
    }

    /** 四角星 */
    void star(GraphicsContext g, double cx, double cy, double r) {
        double s = r * 0.28;
        g.fillPolygon(new double[]{cx, cx + s, cx + r, cx + s, cx, cx - s, cx - r, cx - s},
                new double[]{cy - r, cy - s, cy, cy + s, cy + r, cy + s, cy, cy - s}, 8);
    }
}
