package nl.noportallight.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevent bats from naturally spawning in the Overworld between Y=-64 and Y=-57.
 */
@Mixin(Bat.class)
public abstract class BatSpawnMixin {
    @Inject(
        method = "checkBatSpawnRules",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void noPortalLight$blockLowOverworldBatSpawns(
        EntityType<Bat> type,
        LevelAccessor level,
        EntitySpawnReason spawnReason,
        BlockPos pos,
        RandomSource random,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if (level instanceof Level world
            && world.dimension().identifier().toString().equals("minecraft:overworld")
            && pos.getY() >= -64
            && pos.getY() <= -57) {
            cir.setReturnValue(false);
        }
    }
}
