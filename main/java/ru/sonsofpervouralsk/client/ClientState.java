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

    /** Клубы дыма на экране: {x 0..1, y 0..1, размер, возраст, жизнь, dx, dy}. */
    public static final List<float[]> puffs = new ArrayList<>();

    public static void reset() {
        role = -1;
        active = false;
        drunk = pressure = shownDrunk = shownPressure = 0;
        smoke = sleep = vomit = blink = gameOver = abilityCd = ready = total = 0;
        msgTicks = 0;
        squirrelTicks = 0;
        puffs.clear();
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

    public static float heatI() {
        return Mth.clamp(shownPressure / 100f, 0f, 1f);
    }

    /** Множитель чувствительности мыши: пьяная голова "тяжёлая". */
    public static float turnFactor() {
        if (!active || sleep > 0 || gameOver > 0) return 1f;
        return 1f - 0.45f * Mth.clamp(drunkI() * 1.2f, 0f, 1f);
    }

    public static void tick(Minecraft mc) {
        shownDrunk += (drunk - shownDrunk) * 0.3f;
        shownPressure += (pressure - shownPressure) * 0.3f;
        if (msgTicks > 0) msgTicks--;

        if (!active || mc.player == null || mc.level == null) {
            puffs.clear();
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

        // дым на экране
        puffs.removeIf(pf -> {
            pf[3] += 1f;
            pf[0] += pf[5];
            pf[1] += pf[6];
            return pf[3] >= pf[4];
        });
        if (smoke > 0 && puffs.size() < 12 && RNG.nextFloat() < 0.18f) {
            puffs.add(new float[] {
                    0.15f + RNG.nextFloat() * 0.7f, 1.05f, 50f + RNG.nextFloat() * 70f, 0f,
                    80f + RNG.nextInt(60), (RNG.nextFloat() - 0.5f) * 0.002f, -0.003f - RNG.nextFloat() * 0.002f});
        }

        sway(mc, di);
    }

    /** Шатание: дрейф прицела и шаги в стороны. */
    private static void sway(Minecraft mc, float di) {
        LocalPlayer p = mc.player;
        if (sleep > 0 || gameOver > 0 || mc.gui.screen() != null) return;
        float drunkSway = di < 0.15f ? 0f : di;
        float heatSway = Math.max(0f, (shownPressure - 50f) / 50f) * 0.7f;
        float k = Math.max(drunkSway, heatSway);
        if (k <= 0f) return;

        long t = mc.level.getGameTime();
        float yaw = (float) (Math.sin(t * 0.11) * 0.9 + Math.sin(t * 0.043) * 1.6) * k * 0.4f;
        float pitch = (float) (Math.sin(t * 0.08) + 0.5 * Math.sin(t * 0.19)) * k * 0.25f;
        p.setYRot(p.getYRot() + yaw);
        p.setXRot(Mth.clamp(p.getXRot() + pitch, -90f, 90f));

        double side = (Math.sin(t * 0.1) + 0.6 * Math.sin(t * 0.27)) * 0.012 * k;
        double rad = Math.toRadians(p.getYRot());
        p.setDeltaMovement(p.getDeltaMovement().add(new Vec3(-Math.cos(rad) * side, 0, -Math.sin(rad) * side)));
    }
}
