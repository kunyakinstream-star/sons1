package ru.sonsofpervouralsk.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import ru.sonsofpervouralsk.Balance;
import ru.sonsofpervouralsk.Role;

/** HUD мода: две шкалы, сообщения и все экранные эффекты (опьянение, жар, сигареты, сон). */
public final class Hud {
    private Hud() {}

    private static final String[] SQUIRREL = {
            "...DDDD.......D...D...",
            "..DDOODD......DD..D...",
            ".DDOOOODD.....DO.DO...",
            ".DOOOLOOD.....DDDDDD..",
            "DOOOLLLOOD....DDOODD..",
            "DOOLLLLLOD...DDOOOODD.",
            "DOOLLLLLODDDDDOOOKOOD.",
            "DOOLLLLLDOOOODOOOOOOK.",
            "DOOLLLLDOOOOODDOOOODD.",
            "DOOOLLDOOOOCCCDDOODD..",
            ".DOOOLDOOOCCCCCDDDD...",
            ".DDOOODOOOCCCCCCD.....",
            "..DDOODDOOCCCCCC......",
            "...DDDD.DOOCCCC.......",
            "........DDDDDDDD......",
            "........DDD..DDD......"
    };

    private static int squirrelColor(char c) {
        return switch (c) {
            case 'O' -> 0xFFC8691E;
            case 'D' -> 0xFF6E370F;
            case 'C' -> 0xFFF0D7A5;
            case 'K' -> 0xFF000000;
            case 'L' -> 0xFFE69646;
            default -> 0;
        };
    }

    // =====================================================================
    //  Слой эффектов (под хотбаром)
    // =====================================================================

    public static void renderEffects(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !ClientState.active) return;
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        long time = System.currentTimeMillis();
        float di = ClientState.drunkI();
        float pi = ClientState.pressureI();

        // Цветная "пелена" - плывёт оттенок, картинка как будто двоится.
        if (di > 0.08f) {
            float hue = (time % 12000L) / 12000f;
            float pulse = 0.6f + 0.4f * (float) Math.sin(time / 700.0);
            g.fill(0, 0, w, h, Ui.argb((int) (255 * di * 0.16f * pulse), Ui.hsv(hue, 0.55f, 1f)));
        }
        // Мерцающие "полосы-призраки".
        if (di > 0.3f) {
            for (int y = 0; y < h; y += 9) {
                int off = (int) (Math.sin(time / 400.0 + y * 0.07) * di * 7);
                g.fill(Math.max(0, off), y, Math.min(w, w + off), y + 2, Ui.argb((int) (28 * di), 0xFFFFFF));
            }
        }

        // Жар: красный экран, пульсирует всё чаще.
        if (pi > 0.35f) {
            float k = (pi - 0.35f) / 0.65f;
            float pulse = 0.75f + 0.25f * (float) Math.sin(time / (420.0 - 280.0 * k));
            g.fill(0, 0, w, h, Ui.argb((int) (255 * 0.38f * k * pulse), 0xC01010));
            Ui.vignette(g, w, h, 0x7A0000, 0.7f * k);
        }

        // Тошнит.
        if (ClientState.vomit > 0) {
            g.fill(0, 0, w, h, Ui.argb((int) (255 * 0.45f * (ClientState.vomit / 20f)), 0x6BBF3A));
        }

        // Глюки от сигарет.
        for (int[] gl : ClientState.glitches) {
            int x = gl[0] * w / 1000;
            int y = gl[1] * h / 1000;
            g.fill(x, y, Math.min(w, x + gl[2] * w / 1000), Math.min(h, y + gl[3]), gl[4]);
        }
        if (ClientState.smoke > 0) {
            Ui.vignette(g, w, h, 0x5A4A6A, 0.35f);
        }

        // Белочка.
        if (ClientState.squirrelTicks > 0) {
            drawSquirrel(g, w, h, time);
        }
    }

    private static void drawSquirrel(GuiGraphicsExtractor g, int w, int h, long time) {
        int px = Math.max(2, h / 90);
        int sw = SQUIRREL[0].length();
        float progress = 1f - ClientState.squirrelTicks / 90f;
        float travel = progress * (w + sw * px * 2) - sw * px;
        int baseX = (int) (ClientState.squirrelRight ? travel : w - travel - sw * px);
        int baseY = (int) (h * ClientState.squirrelY + Math.sin(progress * 38) * px * 2);
        for (int row = 0; row < SQUIRREL.length; row++) {
            for (int col = 0; col < sw; col++) {
                char c = SQUIRREL[row].charAt(ClientState.squirrelRight ? col : sw - 1 - col);
                if (c == '.') continue;
                int x = baseX + col * px;
                int y = baseY + row * px;
                g.fill(x, y, x + px, y + px, squirrelColor(c));
            }
        }
    }

    // =====================================================================
    //  Слой интерфейса (под чатом)
    // =====================================================================

    public static void renderUi(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Font font = mc.font;
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        long time = System.currentTimeMillis();

        if (ClientState.active) {
            renderLids(g, w, h);
        }

        if (ClientState.active && ClientState.role >= 0) {
            renderBars(g, font, time);
        } else if (!ClientState.active) {
            renderWaiting(g, font);
        }

        renderMessage(g, font, w, h);

        if (ClientState.active) {
            if (ClientState.gameOver > 0 && Balance.GAME_OVER_TICKS - ClientState.gameOver > 30) {
                Ui.big(g, font, "GAME OVER. В баньке -30°", w / 2, h / 2 - 10, 2.2f, 0xFFE8E8FF);
            } else if (ClientState.sleep > 0 && Balance.SLEEP_TICKS - ClientState.sleep > 40) {
                Ui.big(g, font, "Зачем я набухался..", w / 2, h / 2 - 10, 2.4f, Ui.argb(255, 0xD0C8B8));
                Ui.centered(g, font, "Zzz...  " + (ClientState.sleep / 20) + " с", w / 2, h / 2 + 22, Ui.argb(255, 0x8A8070), false);
            }
        }
    }

    private static void renderLids(GuiGraphicsExtractor g, int w, int h) {
        float di = ClientState.drunkI();
        float closed = 0f;
        if (di >= Balance.STAGE_SLEEPY / 100f) {
            closed = (di - Balance.STAGE_SLEEPY / 100f) / (1f - Balance.STAGE_SLEEPY / 100f) * 0.35f;
        }
        if (ClientState.blink > 0) {
            int b = ClientState.blink;
            float blinkClosed = b > 30 ? (40 - b) / 10f : (b < 10 ? b / 10f : 1f);
            closed = Math.max(closed, blinkClosed);
        }
        if (ClientState.sleep > 0) {
            closed = Math.min(1f, (Balance.SLEEP_TICKS - ClientState.sleep) / 40f);
        }
        if (ClientState.gameOver > 0) {
            closed = Math.max(closed, Math.min(1f, (Balance.GAME_OVER_TICKS - ClientState.gameOver) / 30f));
        }
        Ui.lids(g, w, h, closed);
    }

    private static void renderBars(GuiGraphicsExtractor g, Font font, long time) {
        int x = 6, y = 6, pw = 156, ph = 60;
        Ui.plank(g, x, y, pw, ph);
        // Шкала "Трезвость" заполняется очками опьянения (так задумано).
        Ui.bar(g, font, x + 10, y + 9, pw - 20, 13, ClientState.shownDrunk / 100f, "Трезвость",
                0xFFB8A53A, 0xFFD1521F, time);
        Ui.bar(g, font, x + 10, y + 26, pw - 20, 13, ClientState.shownPressure / 100f, "Давление",
                0xFFB5651D, 0xFFD31C1C, time);

        Role r = Role.byId(ClientState.role);
        if (r != null) {
            String line = r.title + " - " + r.profession;
            g.text(font, line, x + 10, y + 44, Ui.GOLD, true);
            String extra = switch (r) {
                case IVAN -> "Печь твоя";
                case KRANCH -> "Шейкер: ПКМ";
                case GOSHAN -> "Поставка " + fmt(ClientState.abilityCd);
                case EGASH -> ClientState.abilityCd > 0 ? "Стих " + fmt(ClientState.abilityCd) : "Стих готов";
            };
            g.text(font, extra, x + pw - 10 - font.width(extra), y + 44, Ui.PARCH, true);
        }
    }

    private static void renderWaiting(GuiGraphicsExtractor g, Font font) {
        String text = ClientState.role >= 0
                ? "Ждём остальных: " + ClientState.ready + "/" + ClientState.total
                : "Выбери роль: ПКМ с Бюстом Ленина (" + ClientState.ready + "/" + ClientState.total + ")";
        int w = font.width(text) + 20;
        Ui.plank(g, 6, 6, w, 22);
        g.text(font, text, 16, 13, Ui.PARCH, true);
    }

    private static void renderMessage(GuiGraphicsExtractor g, Font font, int w, int h) {
        if (ClientState.msgTicks <= 0 || ClientState.msgText.isEmpty()) return;
        float fade = Math.min(1f, ClientState.msgTicks / 12f);
        int alpha = Math.max(8, (int) (255 * fade));
        if (ClientState.msgStyle == 0) {
            String[] lines = ClientState.msgText.split("\n");
            int tw = 0;
            for (String l : lines) tw = Math.max(tw, font.width(l));
            int pw = tw + 28;
            int ph = lines.length * 11 + 14;
            int px = (w - pw) / 2;
            int py = 12;
            if (fade >= 1f) {
                Ui.plank(g, px, py, pw, ph);
            } else {
                g.fill(px, py, px + pw, py + ph, Ui.argb(alpha, 0x4A2D16));
            }
            for (int i = 0; i < lines.length; i++) {
                Ui.centered(g, font, lines[i], w / 2, py + 8 + i * 11, Ui.argb(alpha, 0xE8D5A5), true);
            }
        } else {
            float scale = ClientState.msgText.contains("\n") ? 1.5f : 2.4f;
            Ui.bigLines(g, font, ClientState.msgText, w / 2, (int) (h * 0.28f), scale, Ui.argb(alpha, 0xD9A441));
        }
    }

    private static String fmt(int ticks) {
        int sec = ticks / 20;
        return (sec / 60) + ":" + String.format("%02d", sec % 60);
    }
}
