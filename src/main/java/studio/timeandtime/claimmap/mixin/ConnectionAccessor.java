package studio.timeandtime.claimmap.mixin;

import io.netty.channel.Channel;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the netty channel behind a Connection (its local address is the
 *  interface the player's TCP connection arrived on). */
@Mixin(Connection.class)
public interface ConnectionAccessor {
	@Accessor("channel")
	Channel claimmap$channel();
}
