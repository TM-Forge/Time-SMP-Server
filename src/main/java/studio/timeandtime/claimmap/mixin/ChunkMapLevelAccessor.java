package studio.timeandtime.claimmap.mixin;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The {@link ServerLevel} a {@link ChunkMap} belongs to. Needed by
 * {@link PlayerTicketBorderMixin} to read that dimension's world border.
 */
@Mixin(ChunkMap.class)
public interface ChunkMapLevelAccessor {

	@Accessor("level")
	ServerLevel timesmp$level();
}
