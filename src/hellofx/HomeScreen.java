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
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.text.TextAlignment;
import java.util.Random;
import static hellofx.Main.H;
import static hellofx.Main.W;

// =====================================================================
//   HOME SCREEN: the first screen. The Garden's photo as background, the title, and two dark-blue buttons:
//   START GAME (the clock screen and the story begin) and SETTING (a window with the game volume, the character
//   volume, the character language and the subtitle language). Everything is saved for the next start.
// =====================================================================
class HomeScreen implements Level {
    static final int W = 1280, H = 720;
    static final double BW = 300, BH = 74, BY = 560;                    // buttons
    static final double SX = 310, GX = 670;                             // x of START GAME and SETTING
    static final double WX = 250, WY = 120, WW = 780, WH = 480;         // settings window
    static final double TX = 590, TW = 300;                             // volume slider track (x, width)

    final Runnable onDone;
    final Canvas canvas = new Canvas(W, H);
    final StackPane view = new StackPane(canvas);
    final Image bg = Assets.image("bg_home.png", false);
    AnimationTimer timer;
    boolean settings;
    int hover = -1, drag = -1;                                          // hovered control, slider being dragged
    double time, mx, my;

    HomeScreen(Runnable onDone) {
        this.onDone = onDone;
        view.setMinSize(W, H); view.setPrefSize(W, H); view.setMaxSize(W, H);
        canvas.setOnMouseMoved(e -> { mx = e.getX(); my = e.getY(); updateHover(); });
        canvas.setOnMouseDragged(e -> { mx = e.getX(); my = e.getY(); if (drag >= 0) setSlider(drag, mx); updateHover(); });
        canvas.setOnMousePressed(e -> { mx = e.getX(); my = e.getY(); press(); });
        canvas.setOnMouseReleased(e -> {
            if (drag >= 0) { if (drag == 0) Sfx.click(); else Sfx.speak(Dialogue.Who.LEO); drag = -1; Settings.save(); }
        });
    }

    @Override public Node view() { return view; }

    @Override public void begin() {
        Sfx.startMusic();
        timer = new AnimationTimer() {
            long last;
            @Override public void handle(long now) {
                if (last == 0) { last = now; return; }
                time += Math.min((now - last) / 1e9, 0.05);
                last = now;
                draw();
            }
        };
        timer.start();
    }

    @Override public void end() { if (timer != null) timer.stop(); }

    @Override public void keyPressed(KeyEvent e) {
        KeyCode k = e.getCode();
        if (settings) { if (k == KeyCode.ESCAPE || k == KeyCode.ENTER) { settings = false; Settings.save(); Sfx.click(); } return; }
        if (k == KeyCode.ENTER || k == KeyCode.SPACE) startGame();
    }

    @Override public void keyReleased(KeyEvent e) { }

    void startGame() { Settings.save(); Sfx.click(); onDone.run(); }

    // ---------- hit tests ----------
    static boolean in(double x, double y, double rx, double ry, double rw, double rh) { return x >= rx && x <= rx + rw && y >= ry && y <= ry + rh; }

    /** Controls: 1 START, 2 SETTING (main screen); 10 BACK, 11/12 character language EN/ZH, 13/14 subtitle EN/ZH (settings window). */
    int controlAt(double x, double y) {
        if (!settings) return in(x, y, SX, BY, BW, BH) ? 1 : in(x, y, GX, BY, BW, BH) ? 2 : -1;
        if (in(x, y, WX + WW / 2 - 110, WY + WH - 84, 220, 52)) return 10;
        if (in(x, y, WX + 70, WY + 330, 120, 44)) return 11;
        if (in(x, y, WX + 196, WY + 330, 120, 44)) return 12;
        if (in(x, y, WX + 420, WY + 330, 120, 44)) return 13;
        if (in(x, y, WX + 546, WY + 330, 120, 44)) return 14;
        return -1;
    }

    int sliderAt(double x, double y) {
        if (!settings) return -1;
        if (in(x, y, TX - 14, WY + 150, TW + 28, 40)) return 0;
        if (in(x, y, TX - 14, WY + 230, TW + 28, 40)) return 1;
        return -1;
    }

    void updateHover() {
        int c = sliderAt(mx, my) >= 0 ? 20 + sliderAt(mx, my) : controlAt(mx, my);
        if (c != hover && c >= 0) Sfx.hover();
        hover = c;
    }

    void setSlider(int which, double x) {
        double v = Math.max(0, Math.min(1, (x - TX) / TW));
        if (which == 0) { Settings.master = v; Sfx.refreshMusic(); } else Settings.voice = v;
    }

    void press() {
        int s = sliderAt(mx, my);
        if (s >= 0) { drag = s; setSlider(s, mx); return; }
        int c = controlAt(mx, my);
        switch (c) {
            case 1: startGame(); break;
            case 2: settings = true; Sfx.click(); break;
            case 10: settings = false; Settings.save(); Sfx.click(); break;
            case 11: Settings.voiceZh = false; Settings.save(); Sfx.click(); break;
            case 12: Settings.voiceZh = true; Settings.save(); Sfx.click(); break;
            case 13: Settings.subZh = false; Settings.save(); Sfx.click(); break;
            case 14: Settings.subZh = true; Settings.save(); Sfx.click(); break;
            default: break;
        }
    }

    // ---------- drawing ----------
    void draw() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.setImageSmoothing(true);
        g.setTextAlign(TextAlignment.LEFT);
        if (bg != null) g.drawImage(bg, 0, 0, W, H);
        else { g.setFill(Color.web("#0B1424")); g.fillRect(0, 0, W, H); }
        g.setFill(new LinearGradient(0, 0, 0, H, false, CycleMethod.NO_CYCLE,        // darken top and bottom: easier to read
                new Stop(0, Color.rgb(4, 10, 24, 0.55)), new Stop(0.45, Color.rgb(4, 10, 24, 0.15)), new Stop(1, Color.rgb(4, 10, 24, 0.78))));
        g.fillRect(0, 0, W, H);
        fireflies(g);
        title(g);
        techButton(g, SX, BY, BW, BH, "START GAME", hover == 1);
        techButton(g, GX, BY, BW, BH, "SETTING", hover == 2);
        g.setTextAlign(TextAlignment.CENTER);
        g.setFont(Dialogue.font(10));
        g.setFill(Color.web("#7DEBFF", 0.55));
        g.fillText("SPACE / ENTER  -  START", W / 2.0, 680);
        if (settings) settingsWindow(g);
        g.setTextAlign(TextAlignment.LEFT);
    }

    void fireflies(GraphicsContext g) {
        Random r = new Random(9);
        for (int i = 0; i < 36; i++) {
            double x = (r.nextDouble() * W + Math.sin(time * 0.4 + i) * 40) % W, y = 120 + r.nextDouble() * 520 - ((time * (6 + i % 5) + i * 31) % 90);
            double a = 0.25 + 0.55 * Math.abs(Math.sin(time * 1.3 + i));
            g.setFill(Color.web("#7DF9E6", a * 0.25));
            g.fillOval(x - 8, y - 8, 16, 16);
            g.setFill(Color.web("#FFFFFF", a));
            g.fillRect(x - 1, y - 1, 3, 3);
        }
    }

    void title(GraphicsContext g) {
        g.setTextAlign(TextAlignment.CENTER);
        g.setFont(Dialogue.font(92));
        double cy = 300 + Math.sin(time * 1.2) * 4;
        g.setFill(Color.web("#27E0FF", 0.18));                          // glow
        for (int i = 0; i < 4; i++) g.fillText("The Garden", W / 2.0 + (i - 1.5) * 3, cy + (i % 2 == 0 ? 3 : -3));
        g.setFill(Color.web("#06142E"));                                // shadow
        g.fillText("The Garden", W / 2.0 + 5, cy + 5);
        g.setFill(Color.web("#E8FBFF"));
        g.fillText("The Garden", W / 2.0, cy);
        g.setFont(Dialogue.font(14));
        g.setFill(Color.web("#7DEBFF", 0.9));
        g.fillText("A MIXED REALITY ADVENTURE", W / 2.0, cy + 54);
        g.setStroke(Color.web("#27E0FF", 0.6));                         // line under the title
        g.setLineWidth(2);
        g.strokeLine(W / 2.0 - 260, cy + 78, W / 2.0 + 260, cy + 78);
    }

    /** Dark-blue game button: cut corners, neon edge; brighter when the mouse is on it. */
    static void techButton(GraphicsContext g, double x, double y, double w, double h, String text, boolean hot) {
        double c = 14;
        double[] xs = {x + c, x + w - c, x + w, x + w, x + w - c, x + c, x, x}, ys = {y, y, y + c, y + h - c, y + h, y + h, y + h - c, y + c};
        if (hot) { g.setStroke(Color.web("#27E0FF", 0.30)); g.setLineWidth(10); g.strokePolygon(xs, ys, 8); }
        g.setFill(new LinearGradient(0, y, 0, y + h, false, CycleMethod.NO_CYCLE,
                new Stop(0, hot ? Color.web("#17407A") : Color.web("#0F2A52")), new Stop(1, hot ? Color.web("#0C2650") : Color.web("#071733"))));
        g.fillPolygon(xs, ys, 8);
        g.setStroke(Color.rgb(39, 224, 255, 0.10));                     // scan lines
        g.setLineWidth(1);
        for (double yy = y + 5; yy < y + h - 3; yy += 4) g.strokeLine(x + 8, yy, x + w - 8, yy);
        g.setStroke(hot ? Color.web("#9BF3FF") : Color.web("#27E0FF"));
        g.setLineWidth(hot ? 3 : 2);
        g.strokePolygon(xs, ys, 8);
        g.setStroke(Color.web("#9BF3FF"));                              // bright corner brackets
        g.setLineWidth(3);
        g.strokeLine(x, y + c + 10, x, y + c); g.strokeLine(x, y + c, x + c, y); g.strokeLine(x + c, y, x + c + 16, y);
        g.strokeLine(x + w, y + h - c - 10, x + w, y + h - c); g.strokeLine(x + w, y + h - c, x + w - c, y + h); g.strokeLine(x + w - c, y + h, x + w - c - 16, y + h);
        g.setTextAlign(TextAlignment.CENTER);
        g.setFont(text.chars().anyMatch(ch -> ch > 0x2E7F) ? Assets.cjk(26, true) : Dialogue.font(24));
        g.setFill(Color.web("#06142E"));
        g.fillText(text, x + w / 2 + 2, y + h / 2 + 11);
        g.setFill(hot ? Color.WHITE : Color.web("#CFF6FF"));
        g.fillText(text, x + w / 2, y + h / 2 + 9);
    }

    void settingsWindow(GraphicsContext g) {
        g.setFill(Color.rgb(2, 6, 16, 0.62));                           // dim the home screen
        g.fillRect(0, 0, W, H);
        Hud.techPanel(g, WX, WY, WW, WH);
        g.setTextAlign(TextAlignment.CENTER);
        g.setFont(Dialogue.font(30));
        g.setFill(Color.web("#E8FBFF"));
        g.fillText("SETTING", WX + WW / 2, WY + 70);
        g.setStroke(Color.web("#27E0FF", 0.5));
        g.setLineWidth(2);
        g.strokeLine(WX + 60, WY + 92, WX + WW - 60, WY + 92);

        slider(g, 0, "GAME VOLUME", Settings.master, WY + 170);
        slider(g, 1, "CHARACTER VOLUME", Settings.voice, WY + 250);

        g.setTextAlign(TextAlignment.LEFT);                             // third row: two language selectors
        g.setFont(Dialogue.font(13));
        g.setFill(Color.web("#A9DFF0"));
        g.fillText("CHARACTER LANGUAGE", WX + 70, WY + 318);
        g.fillText("SUBTITLE LANGUAGE", WX + 420, WY + 318);
        choice(g, WX + 70, WY + 330, "ENGLISH", !Settings.voiceZh, hover == 11);
        choice(g, WX + 196, WY + 330, "中文", Settings.voiceZh, hover == 12);
        choice(g, WX + 420, WY + 330, "ENGLISH", !Settings.subZh, hover == 13);
        choice(g, WX + 546, WY + 330, "中文", Settings.subZh, hover == 14);

        techButton(g, WX + WW / 2 - 110, WY + WH - 84, 220, 52, "BACK", hover == 10);
    }

    void slider(GraphicsContext g, int id, String label, double v, double cy) {
        g.setTextAlign(TextAlignment.LEFT);
        g.setFont(Dialogue.font(14));
        g.setFill(Color.web("#D6F6FF"));
        g.fillText(label, WX + 70, cy + 6);
        g.setFill(Color.web("#12304A"));                                // track
        g.fillRect(TX, cy - 8, TW, 16);
        g.setFill(Color.web("#27E0FF", hover == 20 + id ? 1.0 : 0.85));
        g.fillRect(TX, cy - 8, TW * v, 16);
        g.setStroke(Color.web("#27E0FF", 0.8));
        g.setLineWidth(2);
        g.strokeRect(TX - 2, cy - 10, TW + 4, 20);
        g.setFill(Color.WHITE);                                         // knob
        g.fillRect(TX + TW * v - 6, cy - 16, 12, 32);
        g.setStroke(Color.web("#27E0FF"));
        g.strokeRect(TX + TW * v - 6, cy - 16, 12, 32);
        g.setTextAlign(TextAlignment.RIGHT);
        g.setFont(Dialogue.font(14));
        g.setFill(Color.web("#7DEBFF"));
        g.fillText(Math.round(v * 100) + "%", WX + WW - 46, cy + 6);
    }

    void choice(GraphicsContext g, double x, double y, String text, boolean on, boolean hot) {
        g.setFill(on ? Color.web("#1B6FB5") : Color.web("#0A1D3A"));
        g.fillRect(x, y, 120, 44);
        g.setStroke(on ? Color.web("#9BF3FF") : hot ? Color.web("#27E0FF") : Color.web("#1F5A7A"));
        g.setLineWidth(on ? 3 : 2);
        g.strokeRect(x, y, 120, 44);
        g.setTextAlign(TextAlignment.CENTER);
        g.setFont(text.equals("ENGLISH") ? Dialogue.font(13) : Assets.cjk(20, true));
        g.setFill(on ? Color.WHITE : Color.web("#8FB7CC"));
        g.fillText(text, x + 60, y + 29);
    }
}
