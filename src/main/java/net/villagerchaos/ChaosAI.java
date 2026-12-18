package net.villagerchaos;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;

/** Every villager that has another villager nearby thinks the world is ending. */
public class ChaosAI {
    private static final int NONE = -1, RUN = 0, FIGHT = 1, INSULT = 2, SPIN = 3, LIE = 4;

    private static class State {
        boolean active;
        int mode = NONE, timer, bubble, shoutCd, hitCd;
        VillagerEntity enemy;
        Text oldName;
        boolean oldVisible;
    }

    private static final Map<VillagerEntity, State> STATES = new WeakHashMap<>();

    private static final String[] PANIC = {
        "Erdbeben! Alle rennen!", "Die Welt geht unter!", "Rettet euch!", "Der Himmel faellt runter!",
        "Ein Vulkan! Ein Vulkan!", "Wir werden alle sterben!", "Das Ende ist nah!", "Mama!!!",
        "Es brennt ueberall!", "Eine Flutwelle!", "Lauft um euer Leben!", "Das ist der Weltuntergang!"};
    private static final String[] INSULTS = {
        "Du Trottel!", "Halt die Klappe, du Hohlkopf!", "Das ist alles deine Schuld!", "Du hast doch nur Stroh im Kopf!",
        "Verschwinde, du Idiot!", "Du stinkst nach Schaf!", "Du bist der schlechteste Dorfbewohner ever!",
        "Nimm das, du Bloedmann!", "Ich konnte dich noch nie leiden!", "Du Knallkopf!", "Du hast mir gerade noch gefehlt!"};
    private static final String[] GIVEUP = {
        "Ich gebe auf...", "Ist doch alles egal...", "Weckt mich, wenn es vorbei ist...",
        "Macht ohne mich weiter...", "Ich kann nicht mehr..."};
    private static final String[] DUMB = {
        "Ich bin ein Baum!", "Huehnchen! Ueberall Huehnchen!", "Ich kann fliegen!", "Alles ist Brot!",
        "Baeaeaeh!", "Die Smaragde sprechen zu mir!"};
    private static final String[] KILLER = {"Was habe ich getan?!", "Das wollte ich nicht!", "Selber schuld!", "Noch jemand?!"};

    /** @return true if chaos took over this tick (normal villager AI is skipped). */
    public static boolean tick(VillagerEntity v) {
        if (v.getWorld().isClient) return false;
        ServerWorld w = (ServerWorld) v.getWorld();
        State s = STATES.computeIfAbsent(v, k -> new State());

        if (s.bubble > 0 && --s.bubble == 0) { v.setCustomName(s.oldName); v.setCustomNameVisible(s.oldVisible); }
        if (v.age % 20 == 0)
            s.active = !w.getEntitiesByClass(VillagerEntity.class, v.getBoundingBox().expand(24), o -> o != v && o.isAlive()).isEmpty();

        if (!s.active || v.getCustomer() != null) {
            if (s.mode == LIE) v.wakeUp();
            s.mode = NONE; s.timer = 0; s.enemy = null;
            return false;
        }

        if (s.hitCd > 0) s.hitCd--;
        if (s.shoutCd > 0) s.shoutCd--;
        if (v.isSleeping() && s.mode != LIE) v.wakeUp();
        if (s.timer-- <= 0) pick(v, s, w);

        switch (s.mode) {
            case RUN -> run(v, s);
            case FIGHT -> fight(v, s, w);
            case INSULT -> insult(v, s, w);
            case SPIN -> spin(v, s);
            case LIE -> lie(v, s, w);
            default -> {}
        }
        return true;
    }

    private static List<VillagerEntity> nearby(VillagerEntity v, ServerWorld w, double r) {
        return w.getEntitiesByClass(VillagerEntity.class, v.getBoundingBox().expand(r), o -> o != v && o.isAlive());
    }

    private static void pick(VillagerEntity v, State s, ServerWorld w) {
        if (s.mode == LIE) v.wakeUp();
        List<VillagerEntity> others = nearby(v, w, 16);
        VillagerEntity closest = others.stream().min(Comparator.comparingDouble(v::squaredDistanceTo)).orElse(null);
        int r = v.getRandom().nextInt(100);
        s.enemy = null;
        if (r < 30 || closest == null) { s.mode = RUN; s.timer = 60 + v.getRandom().nextInt(40); }
        else if (r < 60) { s.mode = FIGHT; s.enemy = closest; s.timer = 140; }
        else if (r < 75) { s.mode = INSULT; s.enemy = closest; s.timer = 70; }
        else if (r < 87) { s.mode = SPIN; s.timer = 50; }
        else {
            s.mode = LIE; s.timer = 100 + v.getRandom().nextInt(60);
            speak(v, s, GIVEUP, SoundEvents.ENTITY_VILLAGER_NO, 0.6f);
        }
    }

    private static void run(VillagerEntity v, State s) {
        if (v.getNavigation().isIdle() || v.age % 40 == 0) {
            v.getNavigation().startMovingTo(v.getX() + (v.getRandom().nextDouble() - 0.5) * 24, v.getY(),
                    v.getZ() + (v.getRandom().nextDouble() - 0.5) * 24, 1.6);
        }
        if (v.age % 25 == 0) v.getJumpControl().setActive();
        if (s.shoutCd <= 0 && v.getRandom().nextInt(10) == 0) speak(v, s, PANIC, SoundEvents.ENTITY_VILLAGER_HURT, 1.0f);
    }

    private static void fight(VillagerEntity v, State s, ServerWorld w) {
        VillagerEntity e = s.enemy;
        if (e == null || !e.isAlive()) {
            if (e != null) speak(v, s, KILLER, SoundEvents.ENTITY_VILLAGER_NO, 0.7f);
            s.mode = NONE; s.timer = 0; s.enemy = null;
            return;
        }
        v.getLookControl().lookAt(e);
        if (v.squaredDistanceTo(e) > 2.6) {
            if (v.age % 5 == 0) v.getNavigation().startMovingTo(e, 1.5);
        } else {
            v.getNavigation().stop();
            if (s.hitCd <= 0) {
                s.hitCd = 12;
                v.swingHand(Hand.MAIN_HAND);
                e.damage(w.getDamageSources().mobAttack(v), 3f);
                w.spawnParticles(ParticleTypes.ANGRY_VILLAGER, v.getX(), v.getEyeY() + 0.3, v.getZ(), 3, 0.2, 0.1, 0.2, 0);
                State es = STATES.computeIfAbsent(e, k -> new State());
                if (es.mode != FIGHT || es.enemy == null) {
                    if (e.isSleeping()) e.wakeUp();
                    es.mode = FIGHT; es.enemy = v; es.timer = 100;
                }
            }
        }
        if (s.shoutCd <= 0) speak(v, s, INSULTS, SoundEvents.ENTITY_VILLAGER_NO, 0.8f);
    }

    private static void insult(VillagerEntity v, State s, ServerWorld w) {
        VillagerEntity e = s.enemy;
        if (e == null || !e.isAlive()) { s.mode = NONE; s.timer = 0; s.enemy = null; return; }
        v.getLookControl().lookAt(e);
        if (v.squaredDistanceTo(e) > 9) { if (v.age % 5 == 0) v.getNavigation().startMovingTo(e, 1.2); }
        else v.getNavigation().stop();
        if (s.shoutCd <= 0) {
            speak(v, s, INSULTS, SoundEvents.ENTITY_VILLAGER_NO, 0.9f);
            State es = STATES.computeIfAbsent(e, k -> new State());
            if (es.mode != FIGHT && es.mode != INSULT) { es.mode = INSULT; es.enemy = v; es.timer = 60; }
            if (v.getRandom().nextInt(4) == 0) { s.mode = FIGHT; s.timer = 140; }
        }
    }

    private static void spin(VillagerEntity v, State s) {
        float yaw = v.getYaw() + 40f;
        v.setYaw(yaw); v.setBodyYaw(yaw); v.setHeadYaw(yaw);
        if (v.age % 8 == 0) v.getJumpControl().setActive();
        if (s.shoutCd <= 0) speak(v, s, DUMB, SoundEvents.ENTITY_VILLAGER_AMBIENT, 1.3f);
    }

    private static void lie(VillagerEntity v, State s, ServerWorld w) {
        v.getNavigation().stop();
        v.setSleepingPosition(v.getBlockPos());
        v.setPose(EntityPose.SLEEPING);
        if (v.age % 30 == 0)
            w.spawnParticles(ParticleTypes.FALLING_WATER, v.getX(), v.getY() + 0.4, v.getZ(), 3, 0.2, 0.1, 0.2, 0);
    }

    /** Speech bubble (name tag text above the head) + villager voice sound. */
    private static void speak(VillagerEntity v, State s, String[] lines, SoundEvent sound, float basePitch) {
        String line = lines[v.getRandom().nextInt(lines.length)];
        if (s.bubble <= 0) { s.oldName = v.getCustomName(); s.oldVisible = v.isCustomNameVisible(); }
        v.setCustomName(Text.literal(line));
        v.setCustomNameVisible(true);
        s.bubble = 50;
        s.shoutCd = 35 + v.getRandom().nextInt(30);
        v.playSound(sound, 1.3f, basePitch * (0.8f + v.getRandom().nextFloat() * 0.5f));
    }
}
