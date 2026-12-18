package nl.noportallight.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.LevelChunk;
import nl.noportallight.NoPortalLight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Directs the initial candidate position for natural Overworld monster spawns
 * to a selected portal in the current chunk. Vanilla retains its normal random
 * position offsets and spawn loop; the portal-area validation below rejects
 * candidates that are not the air block directly above a selected portal.
 */
@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerPortalMixin {
    @Inject(
        method = "spawnCategoryForChunk(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V",
        at = @At("HEAD")
    )
    private static void noPortalLight$beginMonsterSpawnPass(
        MobCategory category,
        ServerLevel level,
        LevelChunk chunk,
        NaturalSpawner.SpawnPredicate extraTest,
        NaturalSpawner.AfterSpawnCallback spawnCallback,
        CallbackInfo ci
    ) {
        NoPortalLight.beginNaturalSpawnPass(category, level);
    }

    @Inject(
        method = "spawnCategoryForChunk(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V",
        at = @At("RETURN")
    )
    private static void noPortalLight$endMonsterSpawnPass(
        MobCategory category,
        ServerLevel level,
        LevelChunk chunk,
        NaturalSpawner.SpawnPredicate extraTest,
        NaturalSpawner.AfterSpawnCallback spawnCallback,
        CallbackInfo ci
    ) {
        NoPortalLight.endNaturalSpawnPass();
    }

    @Inject(
        method = "getRandomPosWithin(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/chunk/LevelChunk;)Lnet/minecraft/core/BlockPos;",
        at = @At("RETURN"),
        cancellable = true
    )
    private static void noPortalLight$targetSelectedPortalForMonsterSpawns(
        Level level,
        LevelChunk chunk,
        CallbackInfoReturnable<BlockPos> cir
    ) {
        BlockPos selectedPortalSpawn =
            NoPortalLight.getSelectedPortalSpawnPosition(level, chunk);
        if (selectedPortalSpawn != null) {
            cir.setReturnValue(selectedPortalSpawn);
        }
    }

    /**
     * Final guard for ordinary natural spawn candidates near selected portals.
     * Only the air block immediately above a selected portal is allowed in the
     * portal area; other positions, including glass, are rejected.
     */
    @Inject(
        method = "isValidSpawnPostitionForType(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/world/level/biome/MobSpawnSettings$SpawnerData;Lnet/minecraft/core/BlockPos$MutableBlockPos;D)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void noPortalLight$restrictPortalAreaSpawnsToPortalTop(
        ServerLevel level,
        MobCategory category,
        net.minecraft.world.level.StructureManager structureManager,
        net.minecraft.world.level.chunk.ChunkGenerator generator,
        net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData spawnData,
        BlockPos.MutableBlockPos pos,
        double nearestPlayerDistanceSqr,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if (category != MobCategory.MONSTER
            || !NoPortalLight.isNaturalMonsterSpawnPass()
            || !NoPortalLight.hasSelectedPortalNear(level, pos, 16)) {
            return;
        }

        if (!NoPortalLight.isInsideEolSpawnArea(level, pos)) {
            cir.setReturnValue(false);
        }
    }
}
