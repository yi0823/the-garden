# The Garden – JavaFX puzzle game / 闯关视觉解谜游戏

A story game made with Java and JavaFX: a home screen with settings, a prologue, three mini-game levels and two endings.
用 Java 和 JavaFX 制作的剧情闯关游戏：主页与设置、序章、三个小游戏关卡、两种结局。

| | |
|---|---|
| ![Home](screenshots/garden-home.jpg) | ![Outside](screenshots/garden-outside.jpg) |
| ![Ending](screenshots/garden-true-ending.jpg) | ![Outside](screenshots/garden-level-1.jpg) |
| ![Outside](screenshots/garden-level-2.jpg) | ![Outside](screenshots/garden-level-3.jpg) |

## Gameplay / 玩法
- Level 1: maze / 第 1 关：迷宫
- Level 2: memory cards – match the key pair to open the door / 第 2 关：翻牌记忆，配对钥匙开门
- Level 3: dodge the trucks / 第 3 关：躲避卡车
- Energy ≥ 50% → bad ending; < 50% → true ending / 能量 ≥ 50% 为坏结局，< 50% 为真结局
- English and Chinese subtitles; all sounds are generated in code / 中英文字幕，音效全部由代码生成

## How to run / 运行方法
1. Install JDK 17+ and the [JavaFX SDK](https://gluonhq.com/products/javafx/).
2. Compile and run `hellofx.Main` with:
```
--module-path <javafx-sdk>/lib --add-modules javafx.controls,javafx.fxml,javafx.graphics,javafx.media
```
Pictures and the font are in `src/assets`. The prologue looks up weather/place online; set `Env.ENABLED = false` to turn it off.

Made by Choong Yi Xuan.
