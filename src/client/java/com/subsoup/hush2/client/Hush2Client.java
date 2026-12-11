package com.subsoup.hush2.client;

import com.subsoup.hush2.client.Hush2Config.Fx;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.Random;

public class Hush2Client implements ClientModInitializer {
    private static final EquipmentSlot[] ARMOUR = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

    private final IntifaceClient client = new IntifaceClient();
    private final Random rng = new Random();

    private double pulse = 0;   // short spikes that fade out
    private double cont = 0;    // background effects, rebuilt every tick
    private double lastSent = -1;
    private int tick = 0;

    private float lastHealth = -1;
    private int lastFood = -1;
    private int lastXp = -1;
    private boolean wasOnGround = true;
    private double lastVy = 0;
    private int mineTicks = 0;
    private net.minecraft.core.BlockPos mineBlockPos = null;
    private float mineBlockHardness = 0;
    private Entity lastTarget = null;
    private int lastTargetTick = 0;

    private boolean dying = false;
    private int deathTicks = 0;
    private Vec3 lastPos = null;
    private ResourceKey<Level> lastDim = null;
    private int portalTicks = 0;
    private boolean wasBow = false;
    private int swellTicks = 0;
    private int lastBite = -100;
    private boolean lastMainNear = false;
    private final boolean[] armNear = new boolean[4];
    private boolean hadTotemLike = false;
    private boolean lastMerchant = false;

    private double nearestHostile = 99;
    private double wardenDist = 99;
    private boolean bossNear = false;

    private static double m(Fx fx) { return Hush2Config.get(fx) / 100.0; }

    private void spike(double v, Fx fx) {
        pulse = Math.max(pulse, Math.min(1.0, v * m(fx)));
    }

    private void add(double v, Fx fx) {
        cont += v * m(fx);
    }

    private static int amp(LocalPlayer p, Holder<MobEffect> effect) {
        var inst = p.getEffect(effect);
        return inst == null ? -1 : inst.getAmplifier();
    }

    private static boolean isType(Entity e, String name) {
        return String.valueOf(e.getType()).endsWith("." + name)
            || e.getClass().getSimpleName().equalsIgnoreCase(name.replace("_", ""));
    }

    private void resetState() {
        pulse = 0; cont = 0;
        lastHealth = -1; lastFood = -1; lastXp = -1;
        wasOnGround = true; lastVy = 0; mineTicks = 0; mineBlockPos = null;
        lastTarget = null;
        dying = false; deathTicks = 0;
        lastPos = null; lastDim = null; portalTicks = 0;
        wasBow = false; swellTicks = 0;
        lastMainNear = false; Arrays.fill(armNear, false);
        hadTotemLike = false; lastMerchant = false;
        nearestHostile = 99; wardenDist = 99; bossNear = false;
    }

    private void scanEntities(Minecraft mc, LocalPlayer p) {
        nearestHostile = 99; wardenDist = 99; bossNear = false;
        var box = p.getBoundingBox().inflate(64);
        for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, box)) {
            double d = p.distanceTo(e);
            if (e instanceof Warden w) {
                wardenDist = Math.min(wardenDist, d);
                String pose = w.getPose().name();
                if (pose.equals("SONIC_BOOM") && d < 40) spike(Math.max(0.6, 1.0 - d / 40.0), Fx.WARDEN);
                else if (pose.equals("ROARING") && d < 40) spike(0.7, Fx.WARDEN);
            } else if (e instanceof Monster) {
                if (d < 16) nearestHostile = Math.min(nearestHostile, d);
            }
            if (e instanceof WitherBoss || e instanceof EnderDragon) bossNear = true;
        }
    }

    @Override
    public void onInitializeClient() {
        System.out.println("[Hush2] mod loaded");
        Hush2Config.load();
        client.connect();

        // Placing blocks
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world.isClientSide() && player.getItemInHand(hand).getItem() instanceof BlockItem) {
                spike(0.3, Fx.PLACE);
            }
            return InteractionResult.PASS;
        });

        // Hitting mobs, with a harder crit pulse
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClientSide()) {
                boolean crit = player.fallDistance > 0.0 && !player.onGround()
                    && !player.onClimbable() && !player.isInWater();
                spike(crit ? 0.75 : 0.45, Fx.HIT);
                lastTarget = entity;
                lastTargetTick = tick;
            }
            return InteractionResult.PASS;
        });

        // Lightning
        ClientEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            var p = Minecraft.getInstance().player;
            if (p == null) return;
            if (isType(entity, "lightning_bolt")) {
                double d = entity.distanceTo(p);
                if (d < 48) spike(Math.max(0.4, 1.0 - d / 48.0), Fx.LIGHTNING);
            }
        });

        // Explosions: primed TNT, or a creeper vanishing while still alive
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            var p = Minecraft.getInstance().player;
            if (p == null) return;
            boolean boom = isType(entity, "tnt")
                || (isType(entity, "creeper")
                    && entity instanceof LivingEntity le && le.getHealth() > 0);
            if (boom) {
                double d = entity.distanceTo(p);
                if (d < 16) spike(Math.max(0.5, 1.0 - d / 16.0), Fx.EXPLOSION);
            }
        });

        // Multiplayer: chat messages and players joining
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, time) -> spike(0.3, Fx.CHAT));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay && message.getString().contains("joined the game")) spike(0.2, Fx.CHAT);
        });

        // ---------------- main tick ----------------
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            LocalPlayer p = mc.player;
            if (p == null || mc.level == null || mc.isPaused()) {
                resetState();
                push(0);
                return;
            }
            tick++;
            cont = 0;
            if (tick % 5 == 0) scanEntities(mc, p);

            // death: 3 seconds at full power, then a 3 second fade
            float hp = p.getHealth();
            if (lastHealth > 0 && hp <= 0) { dying = true; deathTicks = 0; }
            if (hp > 0) dying = false;
            double deathLevel = 0;
            if (dying) {
                deathLevel = deathTicks < 60 ? 1.0 : Math.max(0, 1.0 - (deathTicks - 60) / 60.0);
                deathTicks++;
            }

            // damage
            if (lastHealth >= 0 && hp < lastHealth && hp > 0) {
                spike(0.8 + (lastHealth - hp) * 0.05, Fx.DAMAGE);
            }
            lastHealth = hp;

            // heartbeat at 3 hearts or fewer
            if (hp > 0 && hp <= 6) {
                int period = (int) (10 + hp * 3);
                int ph = tick % period;
                if (ph < 3) add(0.7, Fx.HEARTBEAT);
                else if (ph >= 5 && ph < 8) add(0.5, Fx.HEARTBEAT);
            }

            // totem of undying
            boolean totemLike = amp(p, MobEffects.REGENERATION) == 1
                && amp(p, MobEffects.ABSORPTION) == 1
                && amp(p, MobEffects.FIRE_RESISTANCE) >= 0;
            if (totemLike && !hadTotemLike) spike(1.0, Fx.TOTEM);
            hadTotemLike = totemLike;

            // fire, poison, wither
            if (p.isOnFire()) add(0.1 + rng.nextDouble() * 0.25, Fx.FIRE);
            if (amp(p, MobEffects.POISON) >= 0) add(0.12 + 0.1 * Math.sin(tick * 0.35), Fx.POISON);
            if (amp(p, MobEffects.WITHER) >= 0) add(0.15 + 0.12 * Math.sin(tick * 0.3), Fx.POISON);

            // potion moods
            int sp = amp(p, MobEffects.SPEED);
            if (sp >= 0) add(0.04 + 0.03 * (sp + 1) * (0.5 + 0.5 * Math.sin(tick * 1.2)), Fx.POTIONS);
            if (amp(p, MobEffects.SLOWNESS) >= 0) add(0.08, Fx.POTIONS);
            if (amp(p, MobEffects.HASTE) >= 0 || amp(p, MobEffects.STRENGTH) >= 0) add(0.05, Fx.POTIONS);

            // hunger and eating
            int food = p.getFoodData().getFoodLevel();
            if (lastFood >= 0 && food > lastFood) spike(0.25, Fx.HUNGER);
            lastFood = food;
            if (food <= 6) add(0.08, Fx.HUNGER);

            // xp pickup
            int xp = p.totalExperience;
            if (lastXp >= 0 && xp > lastXp) spike(0.2, Fx.XP);
            lastXp = xp;

            // drowning
            if (p.isUnderWater()) {
                int air = p.getAirSupply();
                int maxAir = p.getMaxAirSupply();
                if (air < maxAir) add((1.0 - (double) air / maxAir) * 0.9, Fx.DROWNING);
            }

            // movement rumble
            var v = p.getDeltaMovement();
            double horiz = Math.sqrt(v.x * v.x + v.z * v.z);
            boolean ground = p.onGround();
            if (p.isFallFlying()) {
                add(Math.min(0.8, 0.2 + v.length() * 0.4), Fx.MOVEMENT);
            } else if (p.getVehicle() != null) {
                var vv = p.getVehicle().getDeltaMovement();
                add(Math.min(0.6, Math.sqrt(vv.x * vv.x + vv.z * vv.z) * 1.5), Fx.MOVEMENT);
            } else if (ground) {
                add(Math.min(0.3, horiz * 1.6), Fx.MOVEMENT);
            } else if (v.y > -0.5) {
                add(Math.min(0.25, horiz * 1.2), Fx.MOVEMENT);
            }
            if (p.isShiftKeyDown()) add(0.05, Fx.SNEAK);

            // falling build-up and landing thud
            if (!ground && v.y < -0.5) add(Math.min(0.8, (-v.y - 0.5) * 0.6), Fx.FALLING);
            if (!wasOnGround && ground && lastVy < -0.6 && !p.isInWater()) {
                spike((-lastVy - 0.4) * 0.6, Fx.FALLING);
            }
            wasOnGround = ground;
            lastVy = v.y;

            // mining rumble, and a pulse when the block breaks (harder blocks hit harder)
            if (mc.gameMode != null && mc.gameMode.isDestroying()) {
                mineTicks++;
                add(Math.min(0.7, 0.15 + mineTicks * 0.012), Fx.MINING);
                if (mc.hitResult instanceof BlockHitResult bhr) {
                    mineBlockPos = bhr.getBlockPos();
                    mineBlockHardness = Math.max(0f,
                        mc.level.getBlockState(mineBlockPos).getDestroySpeed(mc.level, mineBlockPos));
                }
            } else {
                if (mineBlockPos != null && mineTicks > 0
                        && mc.level.getBlockState(mineBlockPos).isAir()) {
                    spike(0.4 + mineBlockHardness * 0.08, Fx.BREAK);
                }
                mineBlockPos = null;
                mineTicks = 0;
            }

            // bow and crossbow draw, snap on release
            boolean usingBow = p.isUsingItem()
                && (p.getUseItem().getItem() instanceof BowItem
                    || p.getUseItem().getItem() instanceof CrossbowItem);
            if (usingBow) add(Math.min(0.5, p.getTicksUsingItem() / 20.0 * 0.5), Fx.BOW);
            if (wasBow && !usingBow) spike(0.6, Fx.BOW);
            wasBow = usingBow;

            // dimensions, portals, teleports
            ResourceKey<Level> dim = mc.level.dimension();
            boolean dimChanged = lastDim != null && dim != lastDim;
            if (dimChanged) spike(0.9, Fx.PORTAL);
            lastDim = dim;
            var feet = mc.level.getBlockState(p.blockPosition());
            if (feet.is(Blocks.NETHER_PORTAL) || feet.is(Blocks.END_PORTAL)) {
                portalTicks++;
                add(Math.min(0.8, 0.1 + portalTicks * 0.01), Fx.PORTAL);
            } else {
                portalTicks = 0;
            }
            Vec3 pos = p.position();
            if (lastPos != null && !dimChanged && pos.distanceTo(lastPos) > 6.0) spike(0.8, Fx.TELEPORT);
            lastPos = pos;
            if (dim == Level.NETHER) add(0.05, Fx.DEPTH);
            else if (dim == Level.END) add(0.03, Fx.DEPTH);
            else if (dim == Level.OVERWORLD) {
                double y = p.getY();
                if (y < 40) add(Math.min(0.12, (40 - y) / 104.0 * 0.12), Fx.DEPTH);
            }

            // weather
            if (mc.level.isRaining() && mc.level.canSeeSky(p.blockPosition())) {
                add(mc.level.isThundering() ? 0.12 : 0.05, Fx.WEATHER);
            }
            if (mc.level.isThundering() && swellTicks == 0 && rng.nextInt(300) == 0) swellTicks = 60;
            if (swellTicks > 0) {
                add(0.3 * Math.sin(Math.PI * (60 - swellTicks) / 60.0), Fx.WEATHER);
                swellTicks--;
            }

            // sleeping
            if (p.isSleeping()) add(0.15 + 0.12 * Math.sin(tick * 0.05), Fx.SLEEP);

            // fishing bite
            var hook = p.fishing;
            if (hook != null && hook.isInWater()
                && hook.getDeltaMovement().y < -0.05 && tick - lastBite > 30) {
                spike(0.6, Fx.FISHING);
                lastBite = tick;
            }

            // enchanting table shimmer, villager trade screen
            var screenObj = mc.gui.screen();
            String scr = screenObj == null ? "" : screenObj.getClass().getSimpleName();
            if (scr.equals("EnchantmentScreen")) add(0.12 + 0.1 * Math.sin(tick * 0.25), Fx.ENCHANT);
            boolean merchant = scr.equals("MerchantScreen");
            if (merchant && !lastMerchant) spike(0.25, Fx.TRADE);
            lastMerchant = merchant;

            // tools and armour breaking
            ItemStack main = p.getMainHandItem();
            boolean mainNear = !main.isEmpty() && main.isDamageableItem()
                && main.getDamageValue() >= main.getMaxDamage() - 1;
            if (lastMainNear && main.isEmpty()) spike(0.8, Fx.ITEM_BREAK);
            lastMainNear = mainNear;
            for (int i = 0; i < 4; i++) {
                ItemStack s = p.getItemBySlot(ARMOUR[i]);
                boolean near = !s.isEmpty() && s.isDamageableItem()
                    && s.getDamageValue() >= s.getMaxDamage() - 1;
                if (armNear[i] && s.isEmpty()) spike(0.7, Fx.ITEM_BREAK);
                armNear[i] = near;
            }

            // hostile mob radar, warden heartbeat, boss fights
            if (nearestHostile < 16) {
                int period = (int) (6 + nearestHostile * 1.2);
                if (tick % period < 2) add((1.0 - nearestHostile / 16.0) * 0.35, Fx.MOB_RADAR);
            }
            if (wardenDist < 32) {
                int ph = tick % 40;
                if (ph < 5 || (ph >= 8 && ph < 12)) add((1.0 - wardenDist / 32.0) * 0.6, Fx.WARDEN);
            }
            if (bossNear) add(0.3, Fx.BOSS);

            // kills
            if (lastTarget != null) {
                if (!lastTarget.isAlive()) { spike(0.9, Fx.KILL); lastTarget = null; }
                else if (tick - lastTargetTick > 60) lastTarget = null;
            }

            // random teasing
            if (rng.nextInt(500) == 0) spike(0.15 + rng.nextDouble() * 0.35, Fx.TEASE);

            double total = Math.min(1.0, pulse + cont);
            total = Math.max(total, Math.min(1.0, deathLevel * m(Fx.DEATH)));
            push(total);
            pulse = Math.max(0, pulse - 1.0 / Math.max(2.0, Hush2Config.fadeSeconds() * 20.0));
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
            resetState();
            push(0);
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> client.stop());
        Runtime.getRuntime().addShutdownHook(new Thread(client::stop));
    }

    private void push(double v) {
        v = Math.min(1.0, Math.max(0, v)) * (Hush2Config.master() / 100.0);
        v = Math.round(v * 50) / 50.0; // 2% steps, avoids flooding Intiface
        if (v == lastSent) return;
        lastSent = v;
        client.setIntensity(v);
    }
}