package ru.sonsofpervouralsk.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import ru.sonsofpervouralsk.Balance;
import ru.sonsofpervouralsk.ModItems;
import ru.sonsofpervouralsk.Role;

/** HUD мода: две шкалы, сообщения и все экранные эффекты (опьянение, жара, сигареты, сон, лёд). */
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
        float hi = ClientState.heatI();
        boolean smoking = ClientState.smoke > 0;

        // Лёгкая дымка: контраст чуть падает, картинка "мылится".
        float haze = Math.max(di * 0.07f, smoking ? 0.07f : 0f);
        if (haze > 0.005f) {
            float breathe = 0.85f + 0.15f * (float) Math.sin(time / 900.0);
            g.fill(0, 0, w, h, Ui.argb((int) (255 * haze * breathe), 0xE6E6EE));
        }

        // Затемнение по краям, "дышит" вместе с пьяной головой.
        float dark = Math.min(0.85f, di * 0.6f + (smoking ? 0.22f : 0f));
        if (dark > 0.02f) {
            float thick = 0.20f + di * 0.12f + 0.03f * (float) Math.sin(time / 1100.0);
            Ui.vignette(g, w, h, 0x000000, dark, thick);
        }

        // Жара: красный экран, пульсирует всё чаще.
        if (hi > 0.35f) {
            float k = (hi - 0.35f) / 0.65f;
            float pulse = 0.75f + 0.25f * (float) Math.sin(time / (420.0 - 280.0 * k));
            g.fill(0, 0, w, h, Ui.argb((int) (255 * 0.38f * k * pulse), 0xC01010));
            Ui.vignette(g, w, h, 0x7A0000, 0.7f * k, 0.25f);
        }

        // Тошнит.
        if (ClientState.vomit > 0) {
            g.fill(0, 0, w, h, Ui.argb((int) (255 * 0.45f * (ClientState.vomit / 20f)), 0x6BBF3A));
        }

        // Дымные клубы после затяжки.
        for (float[] pf : ClientState.puffs) {
            float life = pf[3] / pf[4];
            float a = (float) Math.sin(Math.PI * life) * 0.05f;
            int cx = (int) (pf[0] * w);
            int cy = (int) (pf[1] * h);
            int size = (int) (pf[2] * (0.7f + 0.6f * life));
            for (int layer = 0; layer < 4; layer++) {
                int r = size * (4 - layer) / 4;
                g.fill(cx - r, cy - r, cx + r, cy + r, Ui.argb((int) (255 * a), 0xD2D2DC));
            }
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
            renderWaiting(g, font, mc);
        }

        if (ClientState.active && ClientState.gameOver > 0) {
            Ice.render(g, font, w, h, ClientState.gameOver, time);
        }

        renderMessage(g, font, w, h);

        if (ClientState.active && ClientState.gameOver <= 0 && ClientState.sleep > 0
                && Balance.SLEEP_TICKS - ClientState.sleep > 40) {
            Ui.big(g, font, "Зачем я набухался..", w / 2, h / 2 - 10, 2.4f, Ui.argb(255, 0xD0C8B8));
            Ui.centered(g, font, "Zzz...  " + (ClientState.sleep / 20) + " с", w / 2, h / 2 + 22,
                    Ui.argb(255, 0x8A8070), false);
        }
    }

    private static void renderLids(GuiGraphicsExtractor g, int w, int h) {
        if (ClientState.gameOver > 0) return;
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
        Ui.lids(g, w, h, closed);
    }

    private static void renderBars(GuiGraphicsExtractor g, Font font, long time) {
        int x = 8, y = 8, bw = 98;
        drawBar(g, font, x, y, bw, "Опьянение", ClientState.shownDrunk, 0xFFE0A030, 0xFFD1521F, time);
        drawBar(g, font, x, y + 25, bw, "Жара", ClientState.shownPressure, 0xFFE08A2A, 0xFFD31C1C, time);

        Role r = Role.byId(ClientState.role);
        if (r != null) {
            g.text(font, r.title + " - " + r.profession, x, y + 51, Ui.GOLD, true);
            String extra = switch (r) {
                case IVAN -> "Печь твоя";
                case KRANCH -> "Шейкер: ПКМ";
                case GOSHAN -> "Поставка " + fmt(ClientState.abilityCd);
                case EGASH -> ClientState.abilityCd > 0 ? "Стих " + fmt(ClientState.abilityCd) : "Стих готов";
            };
            g.text(font, extra, x, y + 61, Ui.PARCH, true);
        }
    }

    private static void drawBar(GuiGraphicsExtractor g, Font font, int x, int y, int bw, String label, float value,
                                int low, int high, long time) {
        g.text(font, label, x, y, Ui.PARCH, true);
        String pct = Math.round(value) + "%";
        g.text(font, pct, x + bw - font.width(pct), y, 0xFFB8A890, true);
        Ui.slimBar(g, x, y + 10, bw, 9, value / 100f, low, high, time);
    }

    /** Подсказка о выборе роли - только пока игрок держит Бюст Ленина. */
    private static void renderWaiting(GuiGraphicsExtractor g, Font font, Minecraft mc) {
        boolean holdsBust = mc.player.getMainHandItem().is(ModItems.LENIN_BUST)
                || mc.player.getOffhandItem().is(ModItems.LENIN_BUST);
        if (!holdsBust) return;
        String text = ClientState.role >= 0
                ? "Ждём остальных: " + ClientState.ready + "/" + ClientState.total
                : "Выбери роль: ПКМ (" + ClientState.ready + "/" + ClientState.total + ")";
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
