package com.herogolem.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/** All custom AI goals of the Hero. */
public final class HeroGoals {
    private HeroGoals() {}

    /**
     * Priority 1 - whatever the Hero is doing (follow / guard / stay) the moment his owner's
     * health gets critical he teleports/runs to him and fights everything that threatens him.
     */
    public static class ProtectOwnerGoal extends Goal {
        private final HeroGolemEntity hero;
        private Player owner;

        public ProtectOwnerGoal(HeroGolemEntity hero) {
            this.hero = hero;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!hero.isActiveHero()) return false;
            Player o = hero.getOwnerPlayer();
            if (o == null || !o.isAlive() || o.isSpectator() || o.getAbilities().instabuild) return false;
            if (!hero.isOwnerInDanger(o)) return false;
            this.owner = o;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            if (hero.distanceToSqr(owner) > 12 * 12) hero.teleportNear(owner); // "ทันที"
        }

        @Override
        public void tick() {
            if (hero.distanceToSqr(owner) > 24 * 24) hero.teleportNear(owner);

            LivingEntity target = hero.getTarget();
            if (target == null || !target.isAlive() || target.distanceToSqr(owner) > 14 * 14) {
                LivingEntity threat = owner.getLastHurtByMob();
                if (threat == null || !threat.isAlive() || !hero.canAttack(threat)) {
                    threat = hero.findNearestEnemy(owner.position(), 14.0D);
                }
                hero.setTarget(threat);
                target = threat;
            }
            if (target != null) {
                hero.getLookControl().setLookAt(target, 30.0F, 30.0F);
                hero.getNavigation().moveTo(target, 1.4D);
                hero.tryMeleeAttack(target);
            } else if (hero.distanceToSqr(owner) > 9.0D) {
                hero.getNavigation().moveTo(owner, 1.4D);
            } else {
                hero.getNavigation().stop();
                hero.getLookControl().setLookAt(owner, 30.0F, 30.0F);
            }
        }

        @Override
        public void stop() {
            hero.getNavigation().stop();
        }
    }

    /** STAY mode - stands still, only hits what comes into reach. */
    public static class StayGoal extends Goal {
        private final HeroGolemEntity hero;

        public StayGoal(HeroGolemEntity hero) {
            this.hero = hero;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return hero.isActiveHero() && hero.getMode() == HeroGolemEntity.MODE_STAY;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void tick() {
            hero.getNavigation().stop();
            LivingEntity t = hero.getTarget();
            if (t != null && t.isAlive()) {
                hero.getLookControl().setLookAt(t, 30.0F, 30.0F);
                hero.tryMeleeAttack(t);
            }
        }
    }

    /** FOLLOW mode - walks (normal speed) after the owner. */
    public static class FollowOwnerGoal extends Goal {
        private final HeroGolemEntity hero;
        private Player owner;
        private int recalc;

        public FollowOwnerGoal(HeroGolemEntity hero) {
            this.hero = hero;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!hero.isActiveHero() || hero.getMode() != HeroGolemEntity.MODE_FOLLOW) return false;
            Player o = hero.getOwnerPlayer();
            if (o == null || !o.isAlive() || o.isSpectator()) return false;
            if (hero.distanceToSqr(o) < 7 * 7) return false;
            this.owner = o;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return hero.isActiveHero() && hero.getMode() == HeroGolemEntity.MODE_FOLLOW
                    && owner != null && owner.isAlive() && hero.distanceToSqr(owner) > 3.5D * 3.5D;
        }

        @Override
        public void start() {
            recalc = 0;
        }

        @Override
        public void tick() {
            hero.getLookControl().setLookAt(owner, 10.0F, hero.getMaxHeadXRot());
            if (--recalc <= 0) {
                recalc = 10;
                hero.getNavigation().moveTo(owner, 1.0D);
            }
        }

        @Override
        public void stop() {
            hero.getNavigation().stop();
        }
    }

    /** Attack what hurt the owner / what the owner is fighting (like a wolf). */
    public static class OwnerThreatTargetGoal extends TargetGoal {
        private final HeroGolemEntity hero;
        @Nullable private LivingEntity toTarget;
        private int lastHurtBy;
        private int lastHurtMob;

        public OwnerThreatTargetGoal(HeroGolemEntity hero) {
            super(hero, false);
            this.hero = hero;
            this.setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            if (!hero.isActiveHero()) return false;
            Player o = hero.getOwnerPlayer();
            if (o == null) return false;

            LivingEntity hurtBy = o.getLastHurtByMob();
            int ts = o.getLastHurtByMobTimestamp();
            if (hurtBy != null && ts != lastHurtBy && !(hurtBy instanceof Player)
                    && hero.canAttack(hurtBy) && canAttack(hurtBy, TargetingConditions.DEFAULT)) {
                lastHurtBy = ts;
                toTarget = hurtBy;
                return true;
            }
            LivingEntity hit = o.getLastHurtMob();
            int ts2 = o.getLastHurtMobTimestamp();
            if (hit != null && ts2 != lastHurtMob && hit instanceof Enemy
                    && hero.canAttack(hit) && canAttack(hit, TargetingConditions.DEFAULT)) {
                lastHurtMob = ts2;
                toTarget = hit;
                return true;
            }
            return false;
        }

        @Override
        public void start() {
            this.mob.setTarget(toTarget);
            super.start();
        }
    }
}
