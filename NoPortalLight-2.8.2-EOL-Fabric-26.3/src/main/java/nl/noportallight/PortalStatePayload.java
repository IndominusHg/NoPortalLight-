package nl.noportallight;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record PortalStatePayload(String dimension, BlockPos pos, boolean disabled)
    implements CustomPacketPayload {

    public static final Type<PortalStatePayload> TYPE = new Type<>(
        Identifier.fromNamespaceAndPath("no_portal_light", "portal_state")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, PortalStatePayload> CODEC =
        StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            PortalStatePayload::dimension,
            BlockPos.STREAM_CODEC,
            PortalStatePayload::pos,
            ByteBufCodecs.BOOL,
            PortalStatePayload::disabled,
            PortalStatePayload::new
        );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
