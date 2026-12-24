package hellofx;

import javafx.animation.AnimationTimer;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import java.util.ArrayList;
import java.util.List;

/**
 * The Garden (JavaFX). The game is split into these files (all in package hellofx):
 *   Main.java        the launcher: window, scaling, level switching, level-change light
 *   Level.java       the interface every level / screen implements
 *   Common.java      shared classes: Assets, Settings, Sfx, Cast, Sprites, Portraits, Dialogue, Script, Env, Progress, Hud, Flash
 *   HomeScreen.java, Prologue.java, Ending.java   home screen, opening story, the two endings
 *   Level1.java, Level2.java, Level3.java         the three levels
 *
 *   Prologue the real local date and time, then the story starts (SPACE / ENTER / click)
 *   Level 1  maze: find the key, reach the door          (arrow keys / on-screen pad)
 *   Level 2  memory cards: match the key pair, open door (mouse, A/D or arrows to walk)
 *   Level 3  dodge the trucks: collect key, enter door   (A/D, Space, S, Enter)
 *
 * Finishing a level automatically loads the next one (Enter skips the "level clear" screen).
 * After Level 3, Enter starts again from Level 1 (the prologue only plays once).
 *
 * Status bars (all levels): top-left = the two missions of the level, top-right = the energy collected in the whole game
 * so far (class Progress, from Level 1). In Level 3 the trucks are twice as fast once that total is above 50%, and
 * lanes 2-6 start at random (2-3 trucks on the screen at a time) instead of when the player enters a zone.
 *
 * Level change: when a level is cleared, light bursts out of its door (rays, tech rings, sparks) until the screen is white,
 * the next level is built under the light and the light slowly dissolves (class Flash, launcher method startFlash).
 *
 * Story: every conversation is in the Script class (Leo = rules and technology, Clara = the company and the
 * garden, Max = tempts the player to collect Energy). The Dialogue class shows them; Cast draws the people.
 *
 * The Main class is only the launcher: it owns the window, scales the 1280 x 720 game screen to fit,
 * forwards keyboard input to the current level and switches levels when one reports "done".
 *
 * Run (JavaFX needed on the module path):
 *   java --module-path /path/to/javafx-sdk/lib --add-modules javafx.controls hellofx.Main
 */
public class Main extends Application {

    static final double W = 1280, H = 720;

    static final String[] TITLES = {"The Garden", "Prologue", "Level 1 - Maze", "Level 2 - Memory", "Level 3 - Dodge the Trucks", "Ending"};

    Stage stage;
    Scene scene;
    final StackPane host = new StackPane();
    Level cur;
    int idx;

    // level transition (see Flash): a transparent canvas over the game
    final Canvas fx = new Canvas(W, H);
    AnimationTimer fxTimer;
    int fxPhase;                              // 0 = no transition, 1 = light bursts out of the door, 2 = it dissolves
    double fxT, fxX, fxY;
    int fxTarget;
    final java.util.List<WritableImage> history = new ArrayList<>();   // the last screen of every level (the rewind of the bad ending shows them)

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        host.setStyle("-fx-background-color: black;");
        scene = new Scene(host, W, H);
        scene.widthProperty().addListener((o, a, b) -> fit());
        scene.heightProperty().addListener((o, a, b) -> fit());
        // filters run before focus handling, so arrow keys are never swallowed by a control
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> { if (cur != null && fxPhase != 1) cur.keyPressed(e); });   // no input while the light bursts
        scene.addEventFilter(KeyEvent.KEY_RELEASED, e -> { if (cur != null) cur.keyReleased(e); });
        stage.setScene(scene);
        stage.setMinWidth(500);
        stage.setMinHeight(320);
        Env.start();                                        // look up the place and weather in the background (see Env)
        goTo(0);
        stage.show();
        fit();
    }

    /** Letterbox: scale the game screen to the window, keeping 16:9. */
    void fit() {
        if (cur == null) return;
        double s = Math.min(scene.getWidth() / W, scene.getHeight() / H);
        cur.view().setScaleX(s);
        cur.view().setScaleY(s);
        fx.setScaleX(s);
        fx.setScaleY(s);
    }

    void goTo(int i) {
        if (cur != null) cur.end();
        idx = i;
        switch (i) {
            case 0:  cur = new HomeScreen(this::next); break;
            case 1:  cur = new Prologue(this::next); break;
            case 2:  history.clear(); cur = new Level1(this::next); break;
            case 3:  cur = new Level2(this::next); break;
            case 4:  cur = new Level3(this::next); break;
            default: cur = new Ending(() -> goTo(0), () -> goTo(2), history); break;
        }
        fx.setVisible(fxPhase != 0);
        host.getChildren().setAll(cur.view(), fx);          // the light canvas always stays on top
        stage.setTitle(TITLES[i]);
        fit();
        cur.begin();
    }

    /** Called by a level when it is finished. After the last level the game starts over at Level 1 (the prologue is not repeated). */
    void next() {
        if (fxPhase != 0) return;
        int target = idx + 1 < TITLES.length ? idx + 1 : 0;
        if (cur instanceof Prologue || cur instanceof HomeScreen) { Platform.runLater(() -> goTo(target)); return; }   // no light effect after the home screen / prologue
        double[] d = cur.doorCenter();
        startFlash(target, d[0], d[1]);
    }

    /** The door lights up and the light fills the screen (phase 1); when it is all white the next level is built under it
     *  and the light slowly dissolves (phase 2). */
    void startFlash(int target, double x, double y) {
        fxPhase = 1;
        fxT = 0;
        fxX = x;
        fxY = y;
        fxTarget = target;
        fx.setMouseTransparent(false);                      // phase 1 also blocks the mouse
        fx.setVisible(true);
        fxTimer = new AnimationTimer() {
            long last;
            @Override public void handle(long now) {
                if (last == 0) { last = now; return; }
                fxT += Math.min((now - last) / 1e9, 0.05);
                last = now;
                GraphicsContext g = fx.getGraphicsContext2D();
                if (fxPhase == 1) {
                    Flash.burst(g, fxX, fxY, fxT);
                    if (fxT >= Flash.BURST) {                // the screen is white now: change the level underneath
                        fxPhase = 2;
                        fxT = 0;
                        fx.setMouseTransparent(true);        // the next level can be played while the light fades
                        try { history.add(cur.view().snapshot(null, null)); } catch (Exception ignored) { }
                        goTo(fxTarget);
                    }
                } else {
                    Flash.dissolve(g, fxX, fxY, fxT);
                    if (fxT >= Flash.FADE) {
                        g.clearRect(0, 0, W, H);
                        fx.setVisible(false);
                        fxPhase = 0;
                        stop();
                    }
                }
            }
        };
        fxTimer.start();
    }

    public static void main(String[] args) {
        launch(args);
    }

}