package nl.noportallight;

import com.mojang.serialization.Codec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public final class NoPortalLight implements ModInitializer {

    private static final int MAX_PORTAL_BLOCKS = 512;

    // The server-side light engine can run on worker threads. These concurrent
    // caches let it read portal settings without touching SavedData off-thread.
    private static final ConcurrentMap<MinecraftServer, Set<String>> SERVER_DISABLED =
        new ConcurrentHashMap<>();
    private static final ConcurrentMap<String, Set<Long>> CLIENT_DISABLED =
        new ConcurrentHashMap<>();
    private static volatile String CLIENT_DIMENSION;

    // NaturalSpawner chooses one random Y level for each chunk/category pass.
    // During the Overworld monster pass only, redirect that initial candidate
    // to a selected portal block in the same chunk. ThreadLocal keeps parallel
    // work on other threads and non-monster categories unchanged.
    private static final ThreadLocal<Boolean> NATURAL_MONSTER_SPAWN_PASS =
        ThreadLocal.withInitial(() -> false);

    private static final ResourceKey<Item> PORTAL_WAND_KEY =
        ResourceKey.create(
            Registries.ITEM,
            Identifier.fromNamespaceAndPath("no_portal_light", "portal_controller")
        );

    public static final Item PORTAL_WAND = Registry.register(
        BuiltInRegistries.ITEM,
        PORTAL_WAND_KEY,
        new Item(
            new Item.Properties()
                .setId(PORTAL_WAND_KEY)
                .stacksTo(1)
                .rarity(Rarity.RARE)
        )
    );

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.clientboundPlay().register(
            PortalStatePayload.TYPE,
            PortalStatePayload.CODEC
        );

        CreativeModeTabEvents.modifyOutputEvent(
            CreativeModeTabs.TOOLS_AND_UTILITIES
        ).register(entries -> entries.accept(PORTAL_WAND));

        // Load saved portal settings before the lighting engine needs them, then
        // sync them to a joining client and refresh any of those portal blocks
        // that are already loaded in the player's current dimension.
        // Warm the saved-data cache as soon as the server levels are ready. The
        // lighting engine may run on worker threads, so it must never read SavedData
        // directly while a world is being ticked.
        ServerLifecycleEvents.SERVER_STARTED.register(server -> PortalData.get(server));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.player;
            PortalData data = PortalData.get(server);

            for (String savedKey : data.disabled) {
                StoredPortalBlock stored = parseKey(savedKey);
                if (stored == null) {
                    continue;
                }

                BlockPos storedPos = BlockPos.of(stored.packedPos());
                sendPortalState(player, stored.dimension(), storedPos, true);

                // Refresh any saved portal blocks that are currently loaded in any
                // dimension; unloaded chunks use the already-warmed cache when read.
                for (ServerLevel loadedLevel : server.getAllLevels()) {
                    if (loadedLevel.dimension().identifier().toString().equals(stored.dimension())
                        && loadedLevel.hasChunkAt(storedPos)) {
                        loadedLevel.getLightEngine().checkBlock(storedPos);
                    }
                }
            }
        });

        ServerLifecycleEvents.SERVER_STOPPED.register(SERVER_DISABLED::remove);

        // A chunk may contain a previously disabled portal and stored block-light
        // values from before the mod refreshed it. Recheck those portal sources
        // whenever a chunk is loaded, in every dimension.
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
            MinecraftServer server = level.getServer();
            if (server == null) {
                return;
            }

            Set<String> disabled = SERVER_DISABLED.get(server);
            if (disabled == null || disabled.isEmpty()) {
                return;
            }

            String dimension = level.dimension().identifier().toString();
            int chunkX = chunk.getPos().x();
            int chunkZ = chunk.getPos().z();
            for (String savedKey : disabled) {
                StoredPortalBlock stored = parseKey(savedKey);
                if (stored == null || !stored.dimension().equals(dimension)) {
                    continue;
                }

                BlockPos portalPos = BlockPos.of(stored.packedPos());
                if ((portalPos.getX() >> 4) == chunkX && (portalPos.getZ() >> 4) == chunkZ) {
                    level.getLightEngine().checkBlock(portalPos);
                }
            }
        });

        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (!stack.is(PORTAL_WAND)) {
                return InteractionResult.PASS;
            }

            if (world.isClientSide()) {
                return InteractionResult.SUCCESS;
            }

            if (!(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }

            boolean isOperator = serverPlayer.permissions().hasPermission(
                new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)
            );
            if (!isOperator) {
                serverPlayer.sendSystemMessage(
                    Component.literal("Only operators can use the Portal Staff."),
                    true
                );
                return InteractionResult.FAIL;
            }

            BlockPos clickedPos = hit.getBlockPos();
            BlockState clickedState = world.getBlockState(clickedPos);
            if (!clickedState.is(Blocks.NETHER_PORTAL)) {
                serverPlayer.sendSystemMessage(
                    Component.literal("Target a Nether Portal block."),
                    true
                );
                return InteractionResult.FAIL;
            }

            // Treat the connected portal plane as one unit, not one individual
            // purple block. That way one click switches the entire portal.
            Direction.Axis axis = clickedState.getValue(NetherPortalBlock.AXIS);
            List<BlockPos> portalBlocks = collectPortalBlocks(world, clickedPos, axis);
            String dimension = world.dimension().identifier().toString();

            MinecraftServer server = serverPlayer.level().getServer();
            PortalData data = PortalData.get(server);
            boolean wasDisabled = portalBlocks.stream()
                .anyMatch(pos -> data.isDisabled(dimension, pos));
            boolean disable = !wasDisabled;

            for (BlockPos portalPos : portalBlocks) {
                data.setDisabled(dimension, portalPos, disable);
                // Recalculate this block's emitted light now that its setting changed.
                world.getLightEngine().checkBlock(portalPos);
                broadcastPortalState(server, dimension, portalPos, disable);
            }

            data.setDirty();
            serverPlayer.sendSystemMessage(
                Component.literal(
                    disable
                        ? "EOL mode: ON (portal light removed; hostile monster spawns enabled; portal piglins blocked) for " + portalBlocks.size() + " blocks."
                        : "EOL mode: OFF (normal portal light and spawn rules restored) for " + portalBlocks.size() + " blocks."
                ),
                true
            );

            return InteractionResult.SUCCESS;
        });
    }

    private static List<BlockPos> collectPortalBlocks(
        Level level,
        BlockPos start,
        Direction.Axis axis
    ) {
        Direction negative = axis == Direction.Axis.X ? Direction.WEST : Direction.NORTH;
        Direction positive = axis == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
        Direction[] directions = {Direction.UP, Direction.DOWN, negative, positive};

        ArrayDeque<BlockPos> pending = new ArrayDeque<>();
        Set<Long> visited = new HashSet<>();
        List<BlockPos> result = new ArrayList<>();
        pending.add(start.immutable());

        while (!pending.isEmpty() && result.size() < MAX_PORTAL_BLOCKS) {
            BlockPos pos = pending.removeFirst();
            if (!visited.add(pos.asLong()) || !level.hasChunkAt(pos)) {
                continue;
            }

            BlockState state = level.getBlockState(pos);
            if (!state.is(Blocks.NETHER_PORTAL)
                || state.getValue(NetherPortalBlock.AXIS) != axis) {
                continue;
            }

            result.add(pos.immutable());
            for (Direction direction : directions) {
                pending.addLast(pos.relative(direction));
            }
        }

        // The clicked block is already known to be a portal block. This fallback
        // also avoids returning an empty list if a chunk edge interrupted scanning.
        if (result.isEmpty()) {
            result.add(start.immutable());
        }
        return result;
    }

    private static void broadcastPortalState(
        MinecraftServer server,
        String dimension,
        BlockPos pos,
        boolean disabled
    ) {
        PortalStatePayload payload = new PortalStatePayload(dimension, pos, disabled);
        for (ServerPlayer onlinePlayer : server.getPlayerList().getPlayers()) {
            sendPortalState(onlinePlayer, payload);
        }
    }

    private static void sendPortalState(
        ServerPlayer player,
        String dimension,
        BlockPos pos,
        boolean disabled
    ) {
        sendPortalState(player, new PortalStatePayload(dimension, pos, disabled));
    }

    private static void sendPortalState(ServerPlayer player, PortalStatePayload payload) {
        if (ServerPlayNetworking.canSend(player, PortalStatePayload.TYPE)) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    private static StoredPortalBlock parseKey(String key) {
        int separator = key.lastIndexOf('|');
        if (separator <= 0 || separator == key.length() - 1) {
            return null;
        }

        try {
            return new StoredPortalBlock(
                key.substring(0, separator),
                Long.parseLong(key.substring(separator + 1))
            );
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    /** Called by the light-engine mixin on either logical side. */
    public static boolean isPortalLightDisabled(BlockGetter levelView, BlockPos pos) {
        if (!(levelView instanceof Level level)) {
            return false;
        }

        String dimension = level.dimension().identifier().toString();
        if (level.isClientSide()) {
            Set<Long> positions = CLIENT_DISABLED.get(dimension);
            return positions != null && positions.contains(pos.asLong());
        }

        MinecraftServer server = level.getServer();
        if (server == null) {
            return false;
        }

        Set<String> disabled = SERVER_DISABLED.get(server);
        return disabled != null && disabled.contains(PortalData.key(dimension, pos));
    }

    /**
     * Marks the current NaturalSpawner chunk pass. Only the Overworld monster
     * category may target selected portals; every other category remains vanilla.
     */
    public static void beginNaturalSpawnPass(MobCategory category, ServerLevel level) {
        NATURAL_MONSTER_SPAWN_PASS.set(
            category == MobCategory.MONSTER
                && level.dimension().identifier().toString().equals("minecraft:overworld")
        );
    }

    /** Clears the per-thread NaturalSpawner pass marker after the chunk pass. */
    public static void endNaturalSpawnPass() {
        NATURAL_MONSTER_SPAWN_PASS.remove();
    }

    /** True only while vanilla is processing the Overworld monster category. */
    public static boolean isNaturalMonsterSpawnPass() {
        return Boolean.TRUE.equals(NATURAL_MONSTER_SPAWN_PASS.get());
    }

    /**
     * Chooses a loaded, currently existing selected portal block in this chunk
     * and returns the air block directly above it. NaturalSpawner uses this as
     * its initial candidate position so deep-crater height rolls do not almost
     * always miss the portal platform. Returns null to preserve vanilla choice.
     */
    public static BlockPos getSelectedPortalSpawnPosition(Level level, LevelChunk chunk) {
        if (!isNaturalMonsterSpawnPass()
            || !(level instanceof ServerLevel serverLevel)
            || !serverLevel.dimension().identifier().toString().equals("minecraft:overworld")) {
            return null;
        }

        MinecraftServer server = serverLevel.getServer();
        if (server == null) {
            return null;
        }

        Set<String> disabled = SERVER_DISABLED.get(server);
        if (disabled == null || disabled.isEmpty()) {
            return null;
        }

        int chunkX = chunk.getPos().x();
        int chunkZ = chunk.getPos().z();
        String dimensionPrefix = serverLevel.dimension().identifier().toString() + "|";
        List<BlockPos> candidates = new ArrayList<>();

        for (String savedKey : disabled) {
            if (!savedKey.startsWith(dimensionPrefix)) {
                continue;
            }

            StoredPortalBlock stored = parseKey(savedKey);
            if (stored == null) {
                continue;
            }

            BlockPos portalPos = BlockPos.of(stored.packedPos());
            if ((portalPos.getX() >> 4) != chunkX
                || (portalPos.getZ() >> 4) != chunkZ
                || !serverLevel.getBlockState(portalPos).is(Blocks.NETHER_PORTAL)) {
                continue;
            }

            candidates.add(portalPos);
        }

        if (candidates.isEmpty()) {
            return null;
        }

        BlockPos selectedPortal = candidates.get(
            serverLevel.getRandom().nextInt(candidates.size())
        );
        return selectedPortal.above();
    }

    /**
     * Returns true when this chunk contains at least one currently selected
     * portal block. Used by the final natural-spawn validation so that a
     * portal-targeted monster pass cannot spill over onto nearby glass or
     * other blocks in the same chunk.
     */
    public static boolean hasSelectedPortalInChunk(ServerLevel level, BlockPos pos) {
        MinecraftServer server = level.getServer();
        if (server == null) {
            return false;
        }

        Set<String> disabled = SERVER_DISABLED.get(server);
        if (disabled == null || disabled.isEmpty()) {
            return false;
        }

        String dimensionPrefix = level.dimension().identifier().toString() + "|";
        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;

        for (String savedKey : disabled) {
            if (!savedKey.startsWith(dimensionPrefix)) {
                continue;
            }

            StoredPortalBlock stored = parseKey(savedKey);
            if (stored == null) {
                continue;
            }

            BlockPos portalPos = BlockPos.of(stored.packedPos());
            if ((portalPos.getX() >> 4) == chunkX
                && (portalPos.getZ() >> 4) == chunkZ
                && level.getBlockState(portalPos).is(Blocks.NETHER_PORTAL)) {
                return true;
            }
        }

        return false;
    }

    /**
     * Returns true if a currently selected portal is within the horizontal
     * radius of this candidate. This is used only by the final monster-spawn
     * guard, so entity-specific placement rules (notably Enderman's more
     * permissive placement predicate) cannot allow a spawn on nearby glass.
     */
    public static boolean hasSelectedPortalNear(ServerLevel level, BlockPos pos, int horizontalRadius) {
        MinecraftServer server = level.getServer();
        if (server == null) {
            return false;
        }

        Set<String> disabled = SERVER_DISABLED.get(server);
        if (disabled == null || disabled.isEmpty()) {
            return false;
        }

        String dimensionPrefix = level.dimension().identifier().toString() + "|";
        int radiusSqr = horizontalRadius * horizontalRadius;
        for (String savedKey : disabled) {
            if (!savedKey.startsWith(dimensionPrefix)) {
                continue;
            }

            StoredPortalBlock stored = parseKey(savedKey);
            if (stored == null) {
                continue;
            }

            BlockPos portalPos = BlockPos.of(stored.packedPos());
            if (!level.getBlockState(portalPos).is(Blocks.NETHER_PORTAL)) {
                continue;
            }

            int dx = portalPos.getX() - pos.getX();
            int dz = portalPos.getZ() - pos.getZ();
            if (dx * dx + dz * dz <= radiusSqr) {
                return true;
            }
        }

        return false;
    }

    /**
     * The light override is limited to the exact air block above a selected
     * portal block. Positions elsewhere, even higher in the same X/Z column,
     * retain vanilla monster-light checks.
     */
    public static boolean isInsideEolSpawnArea(BlockGetter levelView, BlockPos spawnPos) {
        if (!(levelView instanceof Level level)
            || level.isClientSide()
            || !level.dimension().identifier().toString().equals("minecraft:overworld")) {
            return false;
        }

        BlockPos supportPos = spawnPos.below();
        return level.getBlockState(supportPos).is(Blocks.NETHER_PORTAL)
            && isPortalLightDisabled(level, supportPos);
    }

    /** Updates the active client dimension, used by the portal tint callback. */
    public static void setClientDimension(String dimension) {
        CLIENT_DIMENSION = dimension;
    }

    /** Returns whether the portal at this position is selected in the current client dimension. */
    public static boolean isClientPortalLightDisabled(BlockPos pos) {
        String dimension = CLIENT_DIMENSION;
        if (dimension == null) {
            return false;
        }
        Set<Long> positions = CLIENT_DISABLED.get(dimension);
        return positions != null && positions.contains(pos.asLong());
    }

    /** Stores a server-to-client portal state update in the client light lookup cache. */
    public static void setClientPortalState(String dimension, BlockPos pos, boolean disabled) {
        if (disabled) {
            CLIENT_DISABLED.computeIfAbsent(dimension, ignored -> ConcurrentHashMap.newKeySet())
                .add(pos.asLong());
        } else {
            Set<Long> positions = CLIENT_DISABLED.get(dimension);
            if (positions != null) {
                positions.remove(pos.asLong());
                if (positions.isEmpty()) {
                    CLIENT_DISABLED.remove(dimension, positions);
                }
            }
        }
    }

    public static Set<Long> getClientDisabledPositions(String dimension) {
        Set<Long> positions = CLIENT_DISABLED.get(dimension);
        return positions == null ? Set.of() : Set.copyOf(positions);
    }

    public static void clearClientPortalStates() {
        CLIENT_DISABLED.clear();
        CLIENT_DIMENSION = null;
    }

    private record StoredPortalBlock(String dimension, long packedPos) {
    }

    public static final class PortalData extends SavedData {
        private final Set<String> disabled;

        private static final Codec<PortalData> CODEC = Codec.STRING.listOf().xmap(
            PortalData::new,
            data -> new ArrayList<>(data.disabled)
        );

        private static final SavedDataType<PortalData> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath("no_portal_light", "no_portal_light"),
            PortalData::new,
            CODEC,
            null
        );

        public PortalData() {
            this.disabled = ConcurrentHashMap.newKeySet();
        }

        private PortalData(List<String> disabled) {
            this.disabled = ConcurrentHashMap.newKeySet();
            this.disabled.addAll(disabled);
        }

        public static PortalData get(MinecraftServer server) {
            PortalData data = server.getDataStorage().computeIfAbsent(TYPE);
            SERVER_DISABLED.put(server, data.disabled);
            return data;
        }

        public boolean isDisabled(String dimension, BlockPos pos) {
            return disabled.contains(key(dimension, pos));
        }

        private void setDisabled(String dimension, BlockPos pos, boolean value) {
            String key = key(dimension, pos);
            if (value) {
                disabled.add(key);
            } else {
                disabled.remove(key);
            }
        }

        private static String key(String dimension, BlockPos pos) {
            return dimension + "|" + pos.asLong();
        }

    }
}
