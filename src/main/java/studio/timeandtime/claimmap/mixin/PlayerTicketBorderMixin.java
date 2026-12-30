package studio.timeandtime.claimmap.mixin;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.border.WorldBorder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Chunks outside a dimension's world border must not load just because a
 * player walked up to the edge.
 *
 * <p>{@code DistanceManager$PlayerTicketTracker.onLevelChange(long,int,boolean,boolean)}
 * is where player proximity turns into a {@code PLAYER_LOADING} ticket: the
 * second boolean is "the chunk is now inside view distance". This mixin
 * cancels exactly that add-transition when the chunk lies outside the
 * level's world border, so the ticket is never armed and the chunk system
 * never starts loading or generating it — the player sees the blue wall with
 * void beyond it.
 *
 * <p>Everything else keeps vanilla behaviour: tickets that already exist
 * (an admin teleported someone out there, {@code /forceload}, pregen's
 * FORCED tickets) are never removed here, removes still run, and chunks
 * inside the border are untouched. Applies to every dimension that has a
 * border set — dimensions still on the 60M vanilla default are unaffected.
 *
 * <p>Escape hatch: {@code -Dtimesmp.loadOutsideBorder=true} disables the guard.
 */
@Mixin(targets = "net.minecraft.server.level.DistanceManager$PlayerTicketTracker")
public abstract class PlayerTicketBorderMixin {

	private static final Logger LOGGER = LoggerFactory.getLogger("timesmp-border");
	/** Blocked transitions are reported at INFO at most once per this window (ms). */
	private static final AtomicLong LAST_LOG_MS = new AtomicLong();
	private static final AtomicLong BLOCKED = new AtomicLong();

	@Shadow
	DistanceManager this$0;

	@Inject(method = "onLevelChange(JIZZ)V", at = @At("HEAD"), cancellable = true)
	private void timesmp$blockTicketOutsideBorder(long chunkPos, int level, boolean hadTicket,
			boolean inViewDistance, CallbackInfo ci) {
		// Only the "walked into view → add the ticket" transition is blocked;
		// removes and no-change calls must keep running untouched.
		if (hadTicket || !inViewDistance) return;
		if (Boolean.getBoolean("timesmp.loadOutsideBorder")) return;
		if (!(this$0 instanceof ChunkMapDistanceManagerAccessor dmAccess)) return;
		ChunkMap chunkMap = dmAccess.timesmp$chunkMap();
		if (!(chunkMap instanceof ChunkMapLevelAccessor levelAccess)) return;
		ServerLevel serverLevel = levelAccess.timesmp$level();
		WorldBorder border = serverLevel.getWorldBorder();
		ChunkPos pos = ChunkPos.unpack(chunkPos);
		if (border.isWithinBounds(pos)) return;

		ci.cancel();
		long blocked = BLOCKED.incrementAndGet();
		long now = System.currentTimeMillis();
		long last = LAST_LOG_MS.get();
		if (now - last >= 5_000 && LAST_LOG_MS.compareAndSet(last, now)) {
			LOGGER.info("กันโหลดชังก์นอกบาเรีย: {} ครั้ง (ล่าสุด {} ใน {})",
					blocked, pos, serverLevel.dimension().identifier());
		}
	}
}
