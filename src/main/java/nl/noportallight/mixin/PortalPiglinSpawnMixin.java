package nl.noportallight.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import nl.noportallight.NoPortalLight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Prevent selected portals from running the vanilla portal piglin random tick. */
@Mixin(NetherPortalBlock.class)
public abstract class PortalPiglinSpawnMixin {
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void noPortalLight$preventPortalPiglinSpawn(
        BlockState state,
        ServerLevel level,
        BlockPos pos,
        RandomSource random,
        CallbackInfo ci
    ) {
        if (NoPortalLight.isPortalLightDisabled(level, pos)) {
            ci.cancel();
        }
    }
}
