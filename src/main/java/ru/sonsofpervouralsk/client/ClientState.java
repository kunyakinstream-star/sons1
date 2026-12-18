package ru.sonsofpervouralsk.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import ru.sonsofpervouralsk.Balance;
import ru.sonsofpervouralsk.Net;

/** Всё, что клиент знает о своей игре. Обновляется пакетами с сервера. */
public final class ClientState {
    private ClientState() {}

    public static final Random RNG = new Random();

    public static int role = -1;
    public static boolean active;
    public static float drunk, pressure;
    public static float shownDrunk, shownPressure;
    public static int smoke, sleep, vomit, blink, gameOver, abilityCd, ready, total;

    // сообщение на экране
    public static String msgText = "";
    public static int msgTicks, msgMax, msgStyle;

    // белочка
    public static int squirrelTicks;
    public static int squirrelNext = 120;
    public static float squirrelY;
    public static boolean squirrelRight;

    // глюки от сигарет: {x, y, w, h, argb, ttl} в долях экрана * 1000
    public static final List<int[]> glitches = new ArrayList<>();

    public static void reset() {
        role = -1;
        active = false;
        drunk = pressure = shownDrunk = shownPressure = 0;
        smoke = sleep = vomit = blink = gameOver = abilityCd = ready = total = 0;
        msgTicks = 0;
        squirrelTicks = 0;
        glitches.clear();
    }

    public static void apply(Net.StatePayload p) {
        role = p.role();
        active = p.active();
        drunk = p.drunk();
        pressure = p.pressure();
        smoke = p.smoke();
        sleep = p.sleep();
        vomit = p.vomit();
        blink = p.blink();
        gameOver = p.gameOver();
        abilityCd = p.abilityCd();
        ready = p.ready();
        total = p.total();
    }

    public static void showMessage(Net.MessagePayload m) {
        msgText = m.text();
        msgTicks = m.ticks();
        msgMax = m.ticks();
        msgStyle = m.style();
    }

    /** Опьянение 0..1 с учётом сигарет. */
    public static float drunkI() {
        return Mth.clamp(shownDrunk * (smoke > 0 ? Balance.SMOKE_MULT : 1f) / 100f, 0f, 1f);
    }

    public static float pressureI() {
        return Mth.clamp(shownPressure / 100f, 0f, 1f);
    }

    public static void tick(Minecraft mc) {
        shownDrunk += (drunk - shownDrunk) * 0.3f;
        shownPressure += (pressure - shownPressure) * 0.3f;
        if (msgTicks > 0) msgTicks--;

        if (!active || mc.player == null || mc.level == null) {
            glitches.clear();
            squirrelTicks = 0;
            return;
        }

        float di = drunkI();

        // белочка
        if (squirrelTicks > 0) {
            squirrelTicks--;
        } else if (di >= Balance.STAGE_VOMIT / 100f && sleep == 0) {
            if (--squirrelNext <= 0) {
                squirrelTicks = 90;
                squirrelRight = RNG.nextBoolean();
                squirrelY = 0.55f + RNG.nextFloat() * 0.3f;
                squirrelNext = 160 + RNG.nextInt(240);
            }
        }

        // глюки от сигарет
        glitches.removeIf(gl -> --gl[5] <= 0);
        if (smoke > 0 && RNG.nextFloat() < 0.35f) {
            int color = Ui.argb(70 + RNG.nextInt(90), Ui.hsv(RNG.nextFloat(), 0.8f, 1f));
            glitches.add(new int[] {RNG.nextInt(900), RNG.nextInt(950), 40 + RNG.nextInt(500), 6 + RNG.nextInt(50),
                    color, 2 + RNG.nextInt(5)});
        }
        if (smoke <= 0 && !glitches.isEmpty() && RNG.nextFloat() < 0.3f) glitches.clear();

        sway(mc);
    }

    /** Лёгкое "шатание": дрейф прицела и шаг в сторону. */
    private static void sway(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (sleep > 0 || gameOver > 0 || mc.gui.screen() != null) return;
        float drunkSway = di() < 0.2f ? 0f : di();
        float pressSway = Math.max(0f, (shownPressure - 50f) / 50f) * 0.7f;
        float k = Math.max(drunkSway, pressSway);
        if (k <= 0f) return;

        long t = mc.level.getGameTime();
        float yaw = (float) (Math.sin(t * 0.13) * 0.9 + Math.sin(t * 0.047) * 1.4) * k * 0.35f;
        float pitch = (float) Math.sin(t * 0.09) * k * 0.22f;
        p.setYRot(p.getYRot() + yaw);
        p.setXRot(Mth.clamp(p.getXRot() + pitch, -90f, 90f));

        double side = Math.sin(t * 0.11) * 0.012 * k;
        double rad = Math.toRadians(p.getYRot());
        Vec3 push = new Vec3(-Math.cos(rad) * side, 0, -Math.sin(rad) * side);
        p.setDeltaMovement(p.getDeltaMovement().add(push));
    }

    private static float di() {
        return drunkI();
    }
}
