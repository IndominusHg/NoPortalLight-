package nl.noportallight.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.LevelReader;
import nl.noportallight.NoPortalLight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mobs-Love-Sunlight-inspired spawn scoring adjustment.
 * Vanilla monsters prefer darker positions through getWalkTargetValue.
 * At the exact air block above a selected EOL portal, remove that darkness
 * preference penalty without changing spawn rules anywhere else.
 */
@Mixin(Monster.class)
public abstract class MonsterSpawnPathfindingMixin {
    @Inject(
        method = "getWalkTargetValue(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/LevelReader;)F",
        at = @At("HEAD"),
        cancellable = true
    )
    private void noPortalLight$neutralizeDaylightSpawnPenalty(
        BlockPos pos,
        LevelReader level,
        CallbackInfoReturnable<Float> cir
    ) {
        if (NoPortalLight.isInsideEolSpawnArea(level, pos)) {
            cir.setReturnValue(0.0F);
        }
    }
}
