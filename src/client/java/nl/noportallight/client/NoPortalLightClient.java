package nl.noportallight.client;

import java.util.List;
import java.util.Objects;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import nl.noportallight.NoPortalLight;
import nl.noportallight.PortalStatePayload;

public class NoPortalLightClient implements ClientModInitializer {
    private static volatile boolean geometryRefreshPending;
    private static String lastClientDimension;

    @Override
    public void onInitializeClient() {
        NoPortalLightConfig.load();

        // Use the original animated Minecraft portal texture as the only model layer.
        // In vanilla mode return white so the texture is completely untinted; in
        // custom mode apply the selected RGB value to that original texture.
        BlockColorRegistry.register(List.of(
            new BlockTintSource() {
                @Override
                public int color(BlockState state) {
                    return 0xFFFFFFFF;
                }

                @Override
                public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
                    boolean useVanilla = !NoPortalLight.isClientPortalLightDisabled(pos)
                        || NoPortalLightConfig.activeColorUsesVanilla();
                    return useVanilla
                        ? 0xFFFFFFFF
                        : 0xFF000000 | NoPortalLightConfig.activeColor();
                }
            }
        ), Blocks.NETHER_PORTAL);

        ClientPlayNetworking.registerGlobalReceiver(
            PortalStatePayload.TYPE,
            (payload, context) -> {
                Minecraft client = context.client();
                client.execute(() -> {
                    NoPortalLight.setClientPortalState(
                        payload.dimension(),
                        payload.pos(),
                        payload.disabled()
                    );

                    ClientLevel level = client.level;
                    if (level != null
                        && level.dimension().identifier().toString().equals(payload.dimension())
                        && level.hasChunkAt(payload.pos())) {
                        level.getLightEngine().checkBlock(payload.pos());
                        requestWorldRefresh();
                    }
                });
            }
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null) {
                NoPortalLight.setClientDimension(null);
                lastClientDimension = null;
                return;
            }

            String activeDimension = client.level.dimension().identifier().toString();
            NoPortalLight.setClientDimension(activeDimension);
            if (!Objects.equals(lastClientDimension, activeDimension)) {
                lastClientDimension = activeDimension;
                requestWorldRefresh();
            }

            // Several portal-block state packets may arrive during one tick.
            // Rebuild rendered geometry once after all of those updates.
            if (geometryRefreshPending) {
                client.levelRenderer.invalidateCompiledGeometry(
                    client.level,
                    client.options,
                    client.gameRenderer.mainCamera(),
                    client.getBlockColors()
                );
                geometryRefreshPending = false;
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register(
            (handler, client) -> {
                NoPortalLight.clearClientPortalStates();
                lastClientDimension = null;
                geometryRefreshPending = false;
            }
        );
    }

    public static void requestWorldRefresh() {
        geometryRefreshPending = true;
    }
}
