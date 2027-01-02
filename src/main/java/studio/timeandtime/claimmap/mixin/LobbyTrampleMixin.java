package studio.timeandtime.claimmap.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.timeandtime.claimmap.world.WorldManager;

/**
 * Nothing tramples farmland in the lobby.
 *
 * <p>Vanilla flattens farmland whenever any entity lands on it — a falling
 * block, a mob, another player — which also breaks the crops standing on
 * it. The lobby's decoration plots must survive a crowd walking over them,
 * so the turn-to-dirt step is dropped there (the claim-based
 * {@code FarmlandTrampleMixin} this replaces left with the claim system).</p>
 */
@Mixin(FarmlandBlock.class)
public abstract class LobbyTrampleMixin {

	@Inject(method = "turnToBaseBlock", at = @At("HEAD"), cancellable = true)
	private static void timesmp$keepLobbyFarmland(Entity entity, BlockState state, Level level,
			BlockPos pos, CallbackInfo ci) {
		if (level != null && WorldManager.isLobby(level)) ci.cancel();
	}
}
