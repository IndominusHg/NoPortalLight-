package nl.noportallight.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import nl.noportallight.NoPortalLight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A selected Nether portal may be used as a spawn surface by ordinary mobs,
 * but never by zombified piglins.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class PortalSpawnMixin {
    @Inject(
        method = "isValidSpawn(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/EntityType;)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private void noPortalLight$allowSelectedPortalSpawnSurface(
        BlockGetter level,
        BlockPos pos,
        EntityType<?> entityType,
        CallbackInfoReturnable<Boolean> cir
    ) {
        BlockState state = (BlockState) (Object) this;
        if (!state.is(Blocks.NETHER_PORTAL)
            || !NoPortalLight.isPortalLightDisabled(level, pos)) {
            return;
        }

        cir.setReturnValue(
            entityType.getCategory() == MobCategory.MONSTER
                && entityType != EntityTypes.ZOMBIFIED_PIGLIN
        );
    }
}
