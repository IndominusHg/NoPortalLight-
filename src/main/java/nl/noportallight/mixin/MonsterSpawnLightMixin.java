package nl.noportallight.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.monster.Monster;
import nl.noportallight.NoPortalLight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * In EOL mode, bypass only Monster's vanilla light-level test at positions
 * directly above selected portal columns. The rest of the monster spawn rules
 * continue to run normally in Monster.checkMonsterSpawnRules.
 */
@Mixin(Monster.class)
public abstract class MonsterSpawnLightMixin {
    @Inject(
        method = "isDarkEnoughToSpawn(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void noPortalLight$skipMonsterLightLevelCheck(
        ServerLevelAccessor level,
        BlockPos spawnPos,
        RandomSource random,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if (NoPortalLight.isInsideEolSpawnArea(level.getLevel(), spawnPos)) {
            // Return true only for the vanilla light-level predicate. This does
            // not skip Mob.checkMobSpawnRules, spawn placement, collision,
            // biome, heightmap, or other entity-specific checks.
            cir.setReturnValue(true);
        }
    }

}
