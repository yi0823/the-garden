package hellofx;

import javafx.scene.Node;
import javafx.scene.input.KeyEvent;
import static hellofx.Main.H;
import static hellofx.Main.W;

/** What the launcher needs from a level. */
interface Level {
    Node view();                      // 1280 x 720 node
    void begin();                     // start timers
    void end();                       // stop timers / animations
    void keyPressed(KeyEvent e);
    void keyReleased(KeyEvent e);
    /** Where the exit door is on the 1280 x 720 screen: the light of the level change starts there. */
    default double[] doorCenter() { return new double[]{W / 2, H / 2}; }
}
