package bots;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.entity.ai.attributes.Attributes;

public class Bot extends Zombie {
    public enum Mode { STAY, FOLLOW, GOTO, KILL_HOSTILE, KILL_ALL, MINE }

    public UUID owner;
    private Mode mode = Mode.FOLLOW;
    private Block mineBlock;
    private BlockPos target;
    private int timer;
    private final Set<BlockPos> skipped = new HashSet<>();

    public Bot(Level level) {
        super(EntityType.ZOMBIE, level);
        setInvulnerable(true);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.45);
        setPersistenceRequired();
    }

    @Override protected void registerGoals() {} // no normal zombie behaviour
    @Override protected boolean isSunSensitive() { return false; }
    @Override protected boolean convertsInWater() { return false; }
    @Override public boolean shouldBeSaved() { return false; } // gone after restart

    public void order(Mode newMode, BlockPos pos, Block block) {
        mode = newMode;
        target = pos;
        mineBlock = block;
        timer = 0;
        skipped.clear();
        getNavigation().stop();
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world) || !isAlive()) return;
        switch (mode) {
            case STAY -> {}
            case FOLLOW -> {
                Player p = world.getPlayerByUUID(owner);
                if (p == null) return;
                if (distanceToSqr(p) > 400) setPos(p.position());
                else if (distanceToSqr(p) > 9) getNavigation().moveTo(p, 1.4);
                else getNavigation().stop();
            }
            case GOTO -> getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.4);
            case KILL_HOSTILE, KILL_ALL -> fight(world);
            case MINE -> mine(world);
        }
    }

    private void fight(ServerLevel world) {
        LivingEntity best = null;
        for (Mob m : world.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(24),
                m -> m.isAlive() && !(m instanceof Bot) && (mode == Mode.KILL_ALL || m instanceof Enemy))) {
            if (best == null || distanceToSqr(m) < distanceToSqr(best)) best = m;
        }
        if (best == null) return;
        getNavigation().moveTo(best, 1.4);
        if (distanceToSqr(best) < 9 && tickCount % 15 == 0) doHurtTarget(world, best);
    }

    private void mine(ServerLevel world) {
        if (target == null || !world.getBlockState(target).is(mineBlock)) {
            if (tickCount % 20 != 0) return;
            target = BlockPos.findClosestMatch(blockPosition(), 16, 8,
                    p -> world.getBlockState(p).is(mineBlock) && !skipped.contains(p)).orElse(null);
            timer = 0;
            return;
        }
        timer++;
        if (target.getCenter().distanceToSqr(getEyePosition()) < 20) {
            getNavigation().stop();
            if (timer > 20) {
                world.destroyBlock(target, true, this);
                target = null;
            }
        } else {
            getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.2);
            if (timer > 200) { // can't reach it, try another
                skipped.add(target.immutable());
                target = null;
            }
        }
    }
}
