package ru.sonsofpervouralsk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import ru.sonsofpervouralsk.item.ConsumableItem;

/**
 * Вся серверная логика игры: роли, шкалы, печка, угольки, способности.
 * Состояние хранится в памяти (на время работы сервера).
 */
public final class GameManager {
    private static GameManager instance = new GameManager();

    public static GameManager get() {
        return instance;
    }

    public static void reset() {
        instance = new GameManager();
    }

    public static boolean isIvan(Player p) {
        PlayerState s = instance.states.get(p.getUUID());
        return s != null && s.role == Role.IVAN;
    }

    private record StoveKey(ResourceKey<Level> dim, BlockPos pos) {}

    private static final String[] POEMS = {
            "Печка топится, не гаснет,\nНа душе тепло и ясно.\nПусть давление отпустит -\nПусть в бане станет не так грустно!",
            "Мы сыны Первоуральска,\nНам и холод - не указка.\nВыпил, закусил, присел -\nИ давленье улетело!",
            "Пар клубится, жар гуляет,\nЕгаш рифмы не стесняет.\nОстынь, друг, не кипятись -\nС нами в баньке веселись!"
    };
    private static final String[] BAN_FURNACE = {"Руки прочь!", "Не трогать печь Ивана!"};

    private final Map<UUID, PlayerState> states = new HashMap<>();
    private final Set<StoveKey> litPrev = new HashSet<>();
    private final Map<StoveKey, Integer> emberTimers = new HashMap<>();
    private final Random rng = new Random();

    private MinecraftServer server;
    private boolean active;
    private boolean roundStarted;
    private int gameOverTicks;
    private int tickCounter;

    public PlayerState state(Player p) {
        return states.computeIfAbsent(p.getUUID(), k -> new PlayerState());
    }

    // =====================================================================
    //  Игровой цикл
    // =====================================================================

    public void tick(MinecraftServer server) {
        this.server = server;
        tickCounter++;
        List<ServerPlayer> players = server.getPlayerList().getPlayers();

        for (ServerPlayer p : players) {
            tickCoal(p);
        }

        updateActive(players);

        if (tickCounter % 5 == 0) {
            if (gameOverTicks > 0) {
                gameOverStep(players);
            } else if (active) {
                if (tickCounter % 20 == 0) {
                    scanStoves(players);
                }
                logic(players, 5);
            }
            sync(players);
        }
    }

    private void updateActive(List<ServerPlayer> players) {
        int participants = 0;
        int blockers = 0;
        for (ServerPlayer p : players) {
            PlayerState st = state(p);
            if (st.role != null) participants++;
            else if (!st.optedOut) blockers++;
        }
        // Игра идёт, когда все, кто не вышел из игры, выбрали роль.
        if (blockers == 0 && participants > 0) {
            if (!roundStarted) {
                roundStarted = true;
                onRoundStart(players);
            }
            active = true;
        } else {
            active = false;
            if (participants == 0) roundStarted = false;
        }
    }

    private void onRoundStart(List<ServerPlayer> players) {
        litPrev.clear();
        emberTimers.clear();
        gameOverTicks = 0;
        for (ServerPlayer p : players) {
            PlayerState s = state(p);
            if (s.role == null) continue;
            s.resetBars();
            s.abilityCd = 0;
            giveRoleItems(p, s.role);
            message(p, "Все на местах! Держите баланс...", 100, 1);
        }
    }

    private void logic(List<ServerPlayer> players, int dt) {
        double sec = dt / 20.0;
        for (ServerPlayer p : players) {
            PlayerState s = state(p);
            if (s.role == null) continue;

            if (!p.isAlive()) {
                s.wasDead = true;
                continue;
            }
            if (s.wasDead) {
                s.wasDead = false;
                s.resetBars();
            }

            // ---- сон ----
            if (s.sleep > 0) {
                s.sleep -= dt;
                immobilize(p, 20);
                if (s.sleep <= 0) {
                    s.sleep = 0;
                    s.drunk = Balance.DRUNK_WAKE;
                    message(p, "Голова раскалывается...", 80, 0);
                }
            } else {
                s.drunk = Math.max(0f, s.drunk - (float) (Balance.DRUNK_DECAY_PER_SEC * sec));
            }
            if (s.smoke > 0) s.smoke -= dt;
            if (s.smokePuffs > 0) {
                s.smokePuffs--;
                puff(p);
            }
            if (s.vomit > 0) s.vomit -= dt;
            if (s.blink > 0) s.blink -= dt;

            float eff = s.effectiveDrunk();
            boolean every20 = tickCounter % 20 == 0;

            // ---- стадии опьянения ----
            if (s.sleep <= 0) {
                if (eff >= Balance.STAGE_VOMIT) {
                    s.vomitTimer -= dt;
                    if (s.vomitTimer <= 0) {
                        vomit(p, s);
                        s.vomitTimer = 120 + rng.nextInt(200);
                    }
                }
                if (eff >= Balance.STAGE_SLEEPY) {
                    s.blinkTimer -= dt;
                    if (s.blinkTimer <= 0) {
                        s.blink = 40;
                        s.blinkTimer = 200 + rng.nextInt(300);
                        immobilize(p, 40);
                    }
                }
                if (s.drunk >= 100f) {
                    s.sleep = Balance.SLEEP_TICKS;
                    immobilize(p, 20);
                }
            }

            if (every20) {
                if (eff >= Balance.STAGE_WOBBLE || s.pressure >= 50f) {
                    p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 120, 0, true, false, false));
                }
                if (eff >= 70f) {
                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, eff >= 90f ? 1 : 0, true, false, false));
                }
            }

            // ---- давление ----
            if (s.stoveDist <= Balance.HEAT_RADIUS) {
                s.pressure += (float) (Balance.heatPerSecond(s.pressure) * sec);
            } else if (s.stoveDist >= Balance.COOL_RADIUS) {
                s.pressure -= (float) (Balance.COOL_PER_SEC * sec);
            }
            s.pressure = Math.max(0f, Math.min(100f, s.pressure));
            if (s.pressure >= 100f) {
                s.pressure = 100f;
                kill(p, " сварился в баньке");
                continue;
            }

            // ---- способности ролей ----
            roleTick(p, s, dt, every20);
        }
    }

    private void roleTick(ServerPlayer p, PlayerState s, int dt, boolean every20) {
        switch (s.role) {
            case IVAN -> {
                if (count(p, ModItems.EMBER) >= Balance.EMBERS_PER_PILE) {
                    remove(p, ModItems.EMBER, Balance.EMBERS_PER_PILE);
                    give(p, new ItemStack(ModBlocks.COAL_PILE_ITEM));
                    message(p, "Собрана куча угля! Поставь её где-нибудь...", 80, 0);
                }
            }
            case KRANCH -> {
                if (tickCounter % 100 == 0 && count(p, ModItems.SHAKER) == 0) {
                    give(p, new ItemStack(ModItems.SHAKER));
                }
            }
            case EGASH -> {
                if (s.abilityCd > 0) s.abilityCd = Math.max(0, s.abilityCd - dt);
                if (tickCounter % 100 == 0 && count(p, ModItems.POEM_BOOK) == 0) {
                    give(p, new ItemStack(ModItems.POEM_BOOK));
                }
            }
            case GOSHAN -> {
                s.abilityCd -= dt;
                if (s.abilityCd <= 0) {
                    s.abilityCd = Balance.GOSHAN_PERIOD_TICKS;
                    give(p, new ItemStack(ModItems.CIGARETTES, 2));
                    give(p, new ItemStack(ModItems.CHIPS, 2));
                    message(p, "Гошан достал 2 сигареты и 2 пачки чипсов", 80, 0);
                }
            }
        }
    }

    // =====================================================================
    //  Печка
    // =====================================================================

    private void scanStoves(List<ServerPlayer> players) {
        Set<StoveKey> litNow = new HashSet<>();

        for (ServerPlayer p : players) {
            PlayerState s = state(p);
            if (s.role == null || !p.isAlive()) continue;

            ServerLevel level = (ServerLevel) p.level();
            BlockPos c = p.blockPosition();
            Vec3 body = p.getBoundingBox().getCenter();
            double best = Double.MAX_VALUE;

            for (BlockPos pos : BlockPos.betweenClosed(c.offset(-5, -5, -5), c.offset(5, 5, 5))) {
                BlockState bs = level.getBlockState(pos);
                if (bs.is(Blocks.FURNACE) && bs.getValue(BlockStateProperties.LIT)) {
                    best = Math.min(best, body.distanceTo(Vec3.atCenterOf(pos)));
                    litNow.add(new StoveKey(level.dimension(), pos.immutable()));
                }
            }
            s.stoveDist = best;
        }

        // Печка, которая горела в прошлый раз, а теперь потухла рядом с игроками -> GAME OVER.
        for (StoveKey k : litPrev) {
            if (litNow.contains(k)) continue;
            ServerLevel lv = server.getLevel(k.dim());
            if (lv == null || !lv.hasChunkAt(k.pos())) continue;
            BlockState bs = lv.getBlockState(k.pos());
            boolean stillLit = bs.is(Blocks.FURNACE) && bs.getValue(BlockStateProperties.LIT);
            if (!stillLit && anyPlayerNear(players, k)) {
                triggerGameOver(players);
                break;
            }
        }

        litPrev.clear();
        litPrev.addAll(litNow);
        emberTimers.keySet().retainAll(litNow);

        // Угольки из горящих печей.
        for (StoveKey k : litNow) {
            int t = emberTimers.merge(k, 1, Integer::sum);
            if (t >= Balance.EMBER_PERIOD_SEC) {
                emberTimers.put(k, 0);
                spawnEmber(k);
            }
        }
    }

    private boolean anyPlayerNear(List<ServerPlayer> players, StoveKey k) {
        Vec3 center = Vec3.atCenterOf(k.pos());
        for (ServerPlayer p : players) {
            if (state(p).role == null || !p.isAlive()) continue;
            if (p.level().dimension().equals(k.dim()) && p.getBoundingBox().getCenter().distanceTo(center) <= Balance.COOL_RADIUS) {
                return true;
            }
        }
        return false;
    }

    private void spawnEmber(StoveKey k) {
        ServerLevel lv = server.getLevel(k.dim());
        if (lv == null) return;
        double x = k.pos().getX() + 0.5 + (rng.nextDouble() - 0.5) * 0.8;
        double y = k.pos().getY() + 1.1;
        double z = k.pos().getZ() + 0.5 + (rng.nextDouble() - 0.5) * 0.8;
        ItemEntity e = new ItemEntity(lv, x, y, z, new ItemStack(ModItems.EMBER));
        e.setDeltaMovement((rng.nextDouble() - 0.5) * 0.15, 0.2, (rng.nextDouble() - 0.5) * 0.15);
        lv.addFreshEntity(e);
        lv.sendParticles(ParticleTypes.LAVA, x, y, z, 5, 0.1, 0.1, 0.1, 0.02);
    }

    private void triggerGameOver(List<ServerPlayer> players) {
        if (gameOverTicks > 0) return;
        gameOverTicks = Balance.GAME_OVER_TICKS;
        for (ServerPlayer p : players) {
            if (state(p).role != null) immobilize(p, 40);
        }
    }

    private void gameOverStep(List<ServerPlayer> players) {
        gameOverTicks -= 5;
        for (ServerPlayer p : players) {
            if (state(p).role != null) immobilize(p, 20);
        }
        if (gameOverTicks <= 0) {
            gameOverTicks = 0;
            roundStarted = false; // следующий тик - новый раунд, роли сохраняются
            broadcast(players, "Новый раунд. Разжигай печь, Иван!", 100, 1);
        }
    }

    public InteractionResult onUseBlock(Player player, Level level, BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.PASS;
        if (!level.getBlockState(hit.getBlockPos()).is(Blocks.FURNACE)) return InteractionResult.PASS;
        // Без роли (или с ролью Иван) печь открывается как обычно.
        PlayerState ps = states.get(player.getUUID());
        if (ps == null || ps.role == null || ps.role == Role.IVAN) return InteractionResult.PASS;
        // Приседание с предметом в руке - это установка блока, а не открытие печки.
        if (player.isShiftKeyDown() && (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty())) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer sp) {
            message(sp, BAN_FURNACE[rng.nextInt(BAN_FURNACE.length)], 50, 0);
        }
        return InteractionResult.FAIL;
    }

    // =====================================================================
    //  Угли
    // =====================================================================

    private void tickCoal(ServerPlayer p) {
        PlayerState s = state(p);
        if (!p.isAlive() || p.isSpectator() || p.isCreative()) {
            s.doom = -1;
            return;
        }
        if (s.doom >= 0) {
            s.doom--;
            if (s.doom <= 0) {
                s.doom = -1;
                kill(p, " сгорел на углях");
            }
            return;
        }
        BlockPos pos = p.blockPosition();
        if (p.level().getBlockState(pos).is(ModBlocks.COAL_PILE) && p.getY() < pos.getY() + 0.3) {
            s.doom = Balance.DOOM_TICKS;
            p.setRemainingFireTicks(Balance.DOOM_TICKS + 20);
            message(p, "Угли!.. Ты обречён", 60, 0);
        }
    }

    // =====================================================================
    //  Роли
    // =====================================================================

    public void openRoleScreen(ServerPlayer p) {
        if (server == null) return;
        PlayerState me = state(p);
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        int mask = 0;
        if (players.size() <= Balance.FULL_PLAYERS_FOR_UNIQUE_ROLES) {
            for (ServerPlayer o : players) {
                if (o == p) continue;
                Role r = state(o).role;
                if (r != null) mask |= 1 << r.id;
            }
        }
        int myRole = me.role == null ? -1 : me.role.id;
        ServerPlayNetworking.send(p, new Net.OpenRoleScreenPayload(mask, myRole, active && me.role != null));
    }

    public void selectRole(MinecraftServer server, ServerPlayer p, int roleId) {
        this.server = server;
        if (roleId == -1) {
            leaveGame(p);
            return;
        }
        Role r = Role.byId(roleId);
        if (r == null) return;
        PlayerState s = state(p);
        if (active && s.role != null) {
            message(p, "Роль уже выбрана. До конца раунда судьба решена.", 80, 0);
            return;
        }
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.size() <= Balance.FULL_PLAYERS_FOR_UNIQUE_ROLES) {
            for (ServerPlayer o : players) {
                if (o != p && state(o).role == r) {
                    message(p, "Эту долю уже занял " + o.getName().getString(), 70, 0);
                    return;
                }
            }
        }
        if (s.role != null && s.role != r) clearRoleItems(p, s.role);
        s.role = r;
        s.optedOut = false;
        s.resetBars();

        broadcast(players, p.getName().getString() + " теперь " + r.title, 80, 0);
    }

    private void leaveGame(ServerPlayer p) {
        PlayerState s = state(p);
        if (s.sleep > 0 || gameOverTicks > 0) {
            message(p, "Сейчас не до этого...", 60, 0);
            return;
        }
        if (s.role != null) {
            clearRoleItems(p, s.role);
            p.removeEffect(MobEffects.NAUSEA);
            p.removeEffect(MobEffects.SLOWNESS);
        }
        boolean wasPlaying = s.role != null;
        s.role = null;
        s.optedOut = true;
        s.abilityCd = 0;
        s.resetBars();
        if (server != null) {
            String text = wasPlaying ? p.getName().getString() + " вышел из игры" : "Ты вне игры";
            broadcast(server.getPlayerList().getPlayers(), text, 70, 0);
        }
    }

    private void giveRoleItems(ServerPlayer p, Role role) {
        if (role == Role.KRANCH && count(p, ModItems.SHAKER) == 0) give(p, new ItemStack(ModItems.SHAKER));
        if (role == Role.EGASH && count(p, ModItems.POEM_BOOK) == 0) give(p, new ItemStack(ModItems.POEM_BOOK));
    }

    private void clearRoleItems(ServerPlayer p, Role old) {
        if (old == Role.KRANCH) remove(p, ModItems.SHAKER, 64);
        if (old == Role.EGASH) remove(p, ModItems.POEM_BOOK, 64);
    }

    // =====================================================================
    //  Предметы: напитки, сигареты, чипсы
    // =====================================================================

    public void onConsume(ServerPlayer p, ConsumableItem.Kind kind) {
        PlayerState s = state(p);
        if (!active || s.role == null) {
            message(p, "Игра ещё не началась - шкалы не работают", 60, 0);
            return;
        }
        switch (kind) {
            case BEREZKA -> addDrunk(s, Balance.DRUNK_VODKA);
            case MUSKAT -> addDrunk(s, Balance.DRUNK_WINE);
            case PIVO -> addDrunk(s, Balance.DRUNK_BEER);
            case CIGARETTE -> {
                s.smoke = Balance.SMOKE_TICKS;
                s.smokePuffs = 4;
                addDrunk(s, Balance.DRUNK_CIGARETTE);
                puff(p);
            }
            case CRANCH -> {
                s.drunk = 0;
                s.smoke = 0;
                s.vomit = 0;
                s.blink = 0;
                message(p, "Фу... зато как рукой сняло", 70, 0);
            }
            case CHIPS -> {
                s.pressure = Math.max(0f, s.pressure - Balance.CHIPS_PRESSURE);
                s.drunk = Math.max(0f, s.drunk - Balance.CHIPS_DRUNK);
            }
        }
    }

    private void addDrunk(PlayerState s, float amount) {
        s.drunk = Math.min(100f, s.drunk + amount);
    }

    /** Небольшое облачко дыма у лица. */
    private void puff(ServerPlayer p) {
        ServerLevel lv = (ServerLevel) p.level();
        Vec3 mouth = p.getEyePosition().add(p.getLookAngle().scale(0.45)).add(0, -0.2, 0);
        lv.sendParticles(ParticleTypes.LARGE_SMOKE, mouth.x, mouth.y, mouth.z, 5, 0.1, 0.06, 0.1, 0.01);
        lv.sendParticles(ParticleTypes.CLOUD, mouth.x, mouth.y, mouth.z, 4, 0.12, 0.08, 0.12, 0.01);
    }

    private void vomit(ServerPlayer p, PlayerState s) {
        s.vomit = 20;
        ServerLevel lv = (ServerLevel) p.level();
        Vec3 mouth = p.getEyePosition().add(p.getLookAngle().scale(0.5)).add(0, -0.25, 0);
        lv.sendParticles(ParticleTypes.ITEM_SLIME, mouth.x, mouth.y, mouth.z, 18, 0.15, 0.1, 0.15, 0.08);
        lv.playSound(null, p.blockPosition(), SoundEvents.LLAMA_SPIT, SoundSource.PLAYERS, 1.0f, 0.6f);
        p.getFoodData().setFoodLevel(Math.max(0, p.getFoodData().getFoodLevel() - 2));
        message(p, "Бле-е-е...", 40, 0);
    }

    // =====================================================================
    //  Способности Кранча и Егаша
    // =====================================================================

    public void openShaker(ServerPlayer p) {
        PlayerState s = state(p);
        if (s.role != Role.KRANCH) {
            message(p, "Шейкер слушается только Кранча", 60, 0);
            return;
        }
        if (!active) {
            message(p, "Рано. Сначала все выбирают роли", 60, 0);
            return;
        }
        ServerPlayNetworking.send(p, new Net.OpenShakerPayload());
    }

    public void shake(ServerPlayer p, int a, int b, int c) {
        PlayerState s = state(p);
        if (s.role != Role.KRANCH || !active) return;
        Map<Integer, Integer> need = new HashMap<>();
        for (int slot : new int[] {a, b, c}) {
            if (slot < 0 || slot >= 36) return;
            need.merge(slot, 1, Integer::sum);
        }
        Inventory inv = p.getInventory();
        for (Map.Entry<Integer, Integer> e : need.entrySet()) {
            ItemStack st = inv.getItem(e.getKey());
            if (!ModItems.isMixable(st) || st.getCount() < e.getValue()) {
                message(p, "Кто-то стащил ингредиенты...", 60, 0);
                return;
            }
        }
        for (Map.Entry<Integer, Integer> e : need.entrySet()) {
            inv.getItem(e.getKey()).shrink(e.getValue());
        }
        give(p, new ItemStack(ModItems.CRANCH_DRINK));
        p.level().playSound(null, p.blockPosition(), SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 1.0f, 1.0f);
        message(p, "Кранский напиток готов. Лучше не нюхать!", 80, 0);
    }

    public void readPoem(ServerPlayer p) {
        PlayerState s = state(p);
        if (s.role != Role.EGASH) {
            message(p, "Стихи читает только Егаш", 60, 0);
            return;
        }
        if (!active || gameOverTicks > 0) return;
        if (s.abilityCd > 0) {
            message(p, "Муза отдыхает ещё " + fmt(s.abilityCd), 60, 0);
            return;
        }
        s.abilityCd = Balance.POEM_COOLDOWN_TICKS;
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        for (ServerPlayer o : players) {
            PlayerState os = state(o);
            if (os.role != null) os.pressure = 0f;
        }
        broadcast(players, POEMS[rng.nextInt(POEMS.length)], 160, 1);
    }

    // =====================================================================
    //  Синхронизация и сообщения
    // =====================================================================

    private void sync(List<ServerPlayer> players) {
        int ready = 0;
        int total = 0;
        for (ServerPlayer o : players) {
            PlayerState os = state(o);
            if (os.role != null) {
                ready++;
                total++;
            } else if (!os.optedOut) {
                total++;
            }
        }
        for (ServerPlayer p : players) {
            PlayerState s = state(p);
            ServerPlayNetworking.send(p, new Net.StatePayload(
                    s.role == null ? -1 : s.role.id, active, s.drunk, s.pressure, Math.max(0, s.smoke),
                    s.sleep, Math.max(0, s.vomit), Math.max(0, s.blink), gameOverTicks, Math.max(0, s.abilityCd),
                    ready, total));
        }
    }

    public void message(ServerPlayer p, String text, int ticks, int style) {
        ServerPlayNetworking.send(p, new Net.MessagePayload(text, ticks, style));
    }

    private void broadcast(List<ServerPlayer> players, String text, int ticks, int style) {
        for (ServerPlayer p : new ArrayList<>(players)) {
            message(p, text, ticks, style);
        }
    }

    // =====================================================================
    //  Утилиты
    // =====================================================================

    private void kill(ServerPlayer p, String suffix) {
        if (server != null) {
            server.getPlayerList().broadcastSystemMessage(Component.literal(p.getName().getString() + suffix), false);
        }
        p.kill((ServerLevel) p.level());
    }

    private static void immobilize(ServerPlayer p, int ticks) {
        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks + 10, 6, true, false, false));
    }

    private static String fmt(int ticks) {
        int sec = ticks / 20;
        return (sec / 60) + ":" + String.format("%02d", sec % 60);
    }

    private static int count(Player p, Item item) {
        int n = 0;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.is(item)) n += st.getCount();
        }
        return n;
    }

    private static void remove(Player p, Item item, int amount) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && amount > 0; i++) {
            ItemStack st = inv.getItem(i);
            if (st.is(item)) {
                int take = Math.min(amount, st.getCount());
                st.shrink(take);
                amount -= take;
            }
        }
    }

    private static void give(ServerPlayer p, ItemStack stack) {
        if (!p.getInventory().add(stack) && !stack.isEmpty()) {
            p.drop(stack, false);
        }
    }
}
