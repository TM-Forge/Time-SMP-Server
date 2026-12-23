package studio.timeandtime.claimmap.mixin;

import net.minecraft.network.Connection;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the player's Connection so AuthGate can read the local address the
 *  client reached us on - the fallback host for the embedded resource pack. */
@Mixin(ServerCommonPacketListenerImpl.class)
public interface ListenerConnectionAccessor {
	@Accessor("connection")
	Connection claimmap$connection();
}
