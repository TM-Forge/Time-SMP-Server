package studio.timeandtime.claimmap.mixin;

import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The outer {@link ChunkMap} of {@code ChunkMap$DistanceManager} — the one
 * concrete {@code DistanceManager} the server runs with. Lets
 * {@link PlayerTicketBorderMixin} walk from a ticket tracker up to the level
 * and its world border.
 */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$DistanceManager")
public interface ChunkMapDistanceManagerAccessor {

	@Accessor("this$0")
	ChunkMap timesmp$chunkMap();
}
