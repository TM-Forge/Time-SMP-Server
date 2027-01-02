package studio.timeandtime.claimmap.mixin;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import studio.timeandtime.claimmap.world.WorldManager;

/**
 * Explosions never break blocks in the lobby.
 *
 * <p>The lobby is a menu, not a build site: a stray TNT or a creeper that
 * somehow got in must not chew through the decoration the
 * {@code LobbyDecorationGuard} keeps restoring. Entity damage is left
 * alone — only the block list is emptied for the lobby dimension. The
 * claim-based {@code ServerExplosionMixin} this replaces left with the
 * claim system; the lobby rule is kept here on its own.</p>
 */
@Mixin(ServerExplosion.class)
public abstract class LobbyExplosionMixin {

	@Shadow
	private ServerLevel level;

	@ModifyVariable(method = "interactWithBlocks", at = @At("HEAD"), argsOnly = true)
	private List<BlockPos> timesmp$noBlockDamageInLobby(List<BlockPos> positions) {
		if (positions == null || positions.isEmpty()) return positions;
		if (this.level != null && WorldManager.isLobby(this.level)) return List.of();
		return positions;
	}
}
