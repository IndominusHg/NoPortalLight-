package nl.noportallight.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.BlockLightEngine;
import nl.noportallight.NoPortalLight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockLightEngine.class)
public abstract class BlockLightEngineMixin {
    @Inject(
        method = "getEmission(JLnet/minecraft/world/level/block/state/BlockState;)I",
        at = @At("HEAD"),
        cancellable = true
    )
    private void noPortalLight$removeEmissionForSelectedPortals(
        long blockNode,
        BlockState state,
        CallbackInfoReturnable<Integer> cir
    ) {
        if (!state.is(Blocks.NETHER_PORTAL)) {
            return;
        }

        LightChunkGetter chunkSource =
            ((LightEngineAccessor) (Object) this).noPortalLight$getChunkSource();
        BlockGetter levelView = chunkSource.getLevel();
        BlockPos pos = BlockPos.of(blockNode);

        if (NoPortalLight.isPortalLightDisabled(levelView, pos)) {
            cir.setReturnValue(0);
        }
    }
}
