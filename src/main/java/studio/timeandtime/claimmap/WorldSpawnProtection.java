package studio.timeandtime.claimmap;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles:
 * 1. Random Overworld spawn within 2,000 x 2,000 range (-1000..1000) for new players & bedless respawns.
 * 2. 30-second damage immunity & protection upon entering a world / joining / respawning.
 */
public final class WorldSpawnProtection {
	private static final Gson GSON = new Gson();
	/** Half-size of the random spawn square (blocks): -1000..+1000 on both axes. */
	public static final int RANGE = 1000; // -1000 to +1000 (2000x2000 area)
	private static final int PROTECTION_SECONDS = 30;
	/** Segments in the action-bar protection countdown bar. */
	private static final int PROTECTION_BAR_SEGMENTS = 10;
	/**
	 * Wait a few ticks after join/respawn before changing the player's level.
	 * Teleporting in the same tick the player is added makes vanilla (and VMP)
	 * see two copies of the same UUID and leaves VMP's section map without the
	 * player, which surfaces as "Tried to update ServerPlayer ... when not in map".
	 */
	private static final long LOBBY_TELEPORT_DELAY_TICKS = 5L;
	private final Path file;
	private final Set<UUID> spawnedPlayers = new HashSet<>();
	private final Map<UUID, Long> protectedUntil = new ConcurrentHashMap<>();
	/** Last whole-second protection value shown on the action bar, per player. */
	private final Map<UUID, Integer> protectionCountdown = new ConcurrentHashMap<>();
	/** Players who just joined and may need the lobby teleport re-sent if the client drops it. */
	private final Map<UUID, Long> lobbyTeleportRetryUntil = new ConcurrentHashMap<>();
	/** Deferred lobby teleports: run only after the player has been fully added to the world. */
	private final Map<UUID, PendingLobbyTeleport> pendingLobbyTeleports = new ConcurrentHashMap<>();
	/** Where each player's latest death happened: shown in the respawn chat notice. */
	private final Map<UUID, DeathSpot> deathSpots = new ConcurrentHashMap<>();
	/**
	 * Last lobby-entry notice per player. Entering the lobby runs two deferred
	 * teleports (the spawn-align one and the level-change one), each of which
	 * would otherwise say "คุณกลับมาที่ Lobby" — a death therefore announced
	 * itself twice. Anything repeated inside the window is the same entry.
	 */
	private static final Map<UUID, Long> lastLobbyNoticeAt = new ConcurrentHashMap<>();
	private static final long LOBBY_NOTICE_COOLDOWN_MS = 5000L;

	private record DeathSpot(BlockPos pos, String worldLabel) {
	}

	private record PendingLobbyTeleport(long dueTick, boolean firstTime) {
	}

	public WorldSpawnProtection(Path dataDir) {
		this.file = dataDir.resolve("spawned-players.json");
		load();
	}

	public void register() {
		// 1. On Player Join:
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.getPlayer();
			if (player == null) return;

			boolean isNew = false;
			synchronized (spawnedPlayers) {
				if (!spawnedPlayers.contains(player.getUUID())) {
					spawnedPlayers.add(player.getUUID());
					save();
					isNew = true;
				}
			}

			final boolean firstTime = isNew;
			server.execute(() -> {
				if (!player.isAlive() || player.isRemoved()) return;
				var wm = ClaimMap.instance() != null ? ClaimMap.instance().worldManager() : null;
				boolean hasLobby = wm != null && wm.hasLobbyWorld();
				if (hasLobby) {
					ServerLevel lobby = wm.getLobbyLevel();
					if (lobby != null) {
						if (wm != null && wm.hasMainWorldPosition(player.getUUID()) && player.level() == server.overworld()) {
							wm.recordMainWorldPosition(player);
						}
						// The lobby is the login world, not the respawn point: a
						// bed or /spawnpoint set by the player must survive a
						// relog. Only a player with no respawn point of their own
						// gets the lobby as the fallback.
						if (player.getRespawnConfig() == null) setLobbyRespawn(player, lobby);
						// The login mixin already places the player in the lobby,
						// so no level-change event fires for this join. Apply the
						// lobby rules here instead.
						if (player.level() == lobby) {
							if (!player.permissions().hasPermission(
									net.minecraft.server.permissions.Permissions.COMMANDS_ADMIN)) {
								player.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
							}
							clearProtection(player);
						}
						// Teleport a few ticks later: changing level in the same tick
						// the player is added creates a duplicate player entity and
						// leaves VMP's player-section map out of sync.
						scheduleLobbyTeleport(server, player.getUUID(), firstTime, LOBBY_TELEPORT_DELAY_TICKS);
						return;
					}
				}
				if (firstTime) {
					ServerLevel overworld = server.overworld();
					randomSpawnPlayer(player, overworld, true);
				} else {
					if (!studio.timeandtime.claimmap.world.WorldManager.isLobby(player.level())) {
						grantProtection(player);
					}
				}
			});
		});

		// On Player Disconnect:
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ServerPlayer player = handler.getPlayer();
			if (player != null) {
				lobbyTeleportRetryUntil.remove(player.getUUID());
				pendingLobbyTeleports.remove(player.getUUID());
				deathSpots.remove(player.getUUID());
				lastLobbyNoticeAt.remove(player.getUUID());
				var wm = ClaimMap.instance() != null ? ClaimMap.instance().worldManager() : null;
				if (wm != null) {
					wm.recordPlayerCurrentWorldPosition(player);
				}
			}
		});

		// 2. On Player Death: Clear the saved world position. No death-location
		// message is sent on this brand, and no coordinates are stored.
		//
		// The bed is deliberately left alone. It used to be overwritten with the
		// lobby spawn here, which made every bed and every /spawnpoint useless:
		// respawning went to the lobby no matter what the player had set. The
		// choice is now made in AFTER_RESPAWN (below), once vanilla has already
		// resolved the bed.
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
			if (entity instanceof ServerPlayer player) {
				var wm = ClaimMap.instance() != null ? ClaimMap.instance().worldManager() : null;
				if (wm != null) wm.clearPlayerWorldPositionOnDeath(player);
				// The entity still stands at the death spot when this fires, so
				// remember it here for the respawn notice in chat.
				deathSpots.put(player.getUUID(), new DeathSpot(player.blockPosition(),
						studio.timeandtime.claimmap.world.WorldLabels.label(player.level())));
			}
		});

		// 3. On Player Respawn: the bed when there is one, the lobby otherwise —
		// never a random main-world spot.
		//
		// Vanilla has already resolved the bed by this point: when it is missing
		// the newly spawned player carries a respawn config flagged
		// {@code missingRespawnBlock} (or none at all), which is exactly the
		// "no bed" case RespawnChoice needs.
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			var wm = ClaimMap.instance() != null ? ClaimMap.instance().worldManager() : null;
			boolean hasLobby = wm != null && wm.hasLobbyWorld();
			ServerLevel lobby = hasLobby ? wm.getLobbyLevel() : null;
			BlockPos safe = lobby != null ? lobbySpawnPos(lobby) : null;
			boolean alreadyAtLobbySpawn = newPlayer.level() == lobby && safe != null
					&& nearLobbySpawn(newPlayer, safe);

			// Death point in chat: shown on every respawn path, bed included.
			DeathSpot spot = deathSpots.remove(newPlayer.getUUID());
			if (spot != null) {
				newPlayer.sendSystemMessage(Component.literal(
						"§c[ตาย] §7จุดตาย: §fX: §b" + spot.pos().getX()
								+ " §fY: §b" + spot.pos().getY()
								+ " §fZ: §b" + spot.pos().getZ()
								+ " §7(§f" + spot.worldLabel() + "§7)"));
			}

			RespawnChoice.Kind kind = RespawnChoice.decide(
					newPlayer.getRespawnConfig() != null,
					newPlayer.level() == lobby && !alreadyAtLobbySpawn && hasLobby);

			if (kind == RespawnChoice.Kind.BED) {
				// Vanilla placed the player at their bed; nothing to move.
				grantProtection(newPlayer);
				return;
			}

			// No usable respawn point: the lobby, always.
			if (hasLobby && lobby != null) {
				if (alreadyAtLobbySpawn) {
					// Vanilla respawned directly into the lobby; no level-change
					// event fires here, so apply the lobby rules now.
					if (!newPlayer.permissions().hasPermission(
							net.minecraft.server.permissions.Permissions.COMMANDS_ADMIN)) {
						newPlayer.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
					}
					clearProtection(newPlayer);
					newPlayer.setYRot(lobbyYaw());
					newPlayer.setXRot(lobbyPitch());
					// Routed through the entry notice: the level change this
					// respawn causes schedules the same notice a moment later,
					// and the cooldown keeps it down to one line.
					sendLobbyEntryNotice(newPlayer, false);
					return;
				}
				scheduleLobbyTeleport(newPlayer.level().getServer(), newPlayer.getUUID(), false,
						LOBBY_TELEPORT_DELAY_TICKS);
				return;
			}

			if (!studio.timeandtime.claimmap.world.WorldManager.isLobby(newPlayer.level())) {
				grantProtection(newPlayer);
			}
		});

		// 3. On Dimension / World Change:
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, origin, destination) -> {
			CombatTagManager combat = ClaimMap.combatTag();
			if (combat != null && combat.inCombat(player.getUUID())) {
				// No totem saves them here: leaving a fight through a world
				// change is an escape, not a death a totem may undo.
				combat.killIfTaggedEscape(player, "เปลี่ยนมิติ");
				return;
			}
			boolean enteringLobby = studio.timeandtime.claimmap.world.WorldManager.isLobby(destination);
			boolean leavingLobby = studio.timeandtime.claimmap.world.WorldManager.isLobby(origin);
			if (enteringLobby) {
				if (!player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_ADMIN)) {
					player.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
				}
				clearProtection(player);
				// Any entry from another world (command, portal, tpa, respawn)
				// must land on the exact lobby spawn. The deferred teleport runs
				// after the level change has finished; if the player is already
				// exactly there, processPending skips it.
				scheduleLobbyTeleport(destination.getServer(), player.getUUID(), false, 2L);
			} else {
				if (leavingLobby) {
					if (player.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.ADVENTURE) {
						player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
					}
				}
				grantProtection(player);
			}
		});

		// 4. Damage Cancellation while protected or in lobby:
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer player) {
				if (isProtected(player.getUUID()) && stillProtectedHere(player, source)) {
					return false;
				}
				if (studio.timeandtime.claimmap.world.WorldManager.isLobby(player.level())) {
					return false;
				}
			}
			return true;
		});

		// 5. Server Tick to expire protection cleanly:
		ServerTickEvents.END_SERVER_TICK.register(server -> tick());
	}

	public void tick() {
		long now = System.currentTimeMillis();
		var server = ClaimMap.getServer();
		for (Map.Entry<UUID, Long> entry : protectedUntil.entrySet()) {
			UUID uuid = entry.getKey();
			long remaining = entry.getValue() - now;
			if (remaining <= 0) {
				protectedUntil.remove(uuid);
				protectionCountdown.remove(uuid);
				if (server != null) {
					ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
					if (sp != null && !studio.timeandtime.claimmap.world.WorldManager.isLobby(sp.level())) {
						ActionBar.send(sp, "§e[ระบบคุ้มครอง] หมดเวลาคุ้มครองความปลอดภัย "
								+ PROTECTION_SECONDS + " วินาทีแล้ว");
					}
				}
				continue;
			}
			if (server == null) continue;
			ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
			if (sp == null || studio.timeandtime.claimmap.world.WorldManager.isLobby(sp.level())) continue;
			// Emulate the removed potion buffs every tick so fire and drowning
			// cannot hurt (or even visually bother) a protected player.
			applyProtectionGuard(sp);
			// Refresh the action-bar countdown only when the whole-second value
			// changes, so the overlay updates once per second, not once per tick.
			int secondsLeft = (int) ((remaining + 999L) / 1000L);
			Integer shown = protectionCountdown.get(uuid);
			if (shown != null && shown == secondsLeft) continue;
			protectionCountdown.put(uuid, secondsLeft);
			ActionBar.send(sp, protectionCountdownText(secondsLeft));
			// Only chirp on the final few seconds so the 30s countdown is not noisy.
			if (secondsLeft <= 5) {
				NotifySounds.teleportCountdown(sp, secondsLeft);
			}
		}
		// The lobby sweep only uses the player list and a Y check; 4x a second is
		// plenty and keeps it off the tick path for every online player.
		if (server != null && server.getTickCount() % 5 == 0) {
			for (ServerPlayer player : java.util.List.copyOf(ClaimMap.getServer().getPlayerList().getPlayers())) {
				if (studio.timeandtime.claimmap.world.WorldManager.isLobby(player.level())) {
					// Hunger is no longer refilled in the lobby: the food bar drops in
					// every world. Lobby damage is still cancelled, so starving cannot
					// kill a player there.
					// Void safety: the lobby map sits on top of the world floor, so a
					// player who slips past the bottom edge would fall forever. Put
					// them back on the safe spawn immediately.
					if (player.level() instanceof ServerLevel lobbyLevel
							&& player.getY() < lobbyLevel.getMinY() + 0.5) {
						BlockPos safe = studio.timeandtime.claimmap.world.WorldManager.findSafeLobbySpawn(lobbyLevel);
						player.teleportTo(lobbyLevel, safe.getX() + 0.5, safe.getY(), safe.getZ() + 0.5,
								Set.of(), lobbyYaw(), lobbyPitch(), true);
						ActionBar.send(player, "§e[Lobby] คุณตกนอกแมพ ระบบดึงกลับจุดเกิดให้แล้ว");
					}
				}
			}
		}
		if (server != null) {
			processPendingLobbyTeleports(server);
			long tick = server.getTickCount();
			for (var it = lobbyTeleportRetryUntil.entrySet().iterator(); it.hasNext(); ) {
				var entry = it.next();
				UUID uuid = entry.getKey();
				ServerPlayer player = server.getPlayerList().getPlayer(uuid);
				if (player == null || tick > entry.getValue()) {
					it.remove();
					continue;
				}
				// A deferred teleport for this player is already queued; do not
				// race it with a second level change.
				if (pendingLobbyTeleports.containsKey(uuid)) continue;
				// A level change closes whatever container the client has open, so
				// retrying the spawn teleport under an open menu shuts the world
				// picker (/wo) in the player's face. Let them finish reading it and
				// retry on a later tick instead; the retry window still bounds it.
				if (player.hasContainerOpen()) continue;
				var wm = ClaimMap.instance() != null ? ClaimMap.instance().worldManager() : null;
				if (wm == null || !wm.hasLobbyWorld()) {
					it.remove();
					continue;
				}
				ServerLevel lobbyLevel = wm.getLobbyLevel();
				if (lobbyLevel == null) {
					it.remove();
					continue;
				}
				BlockPos safe = lobbySpawnPos(lobbyLevel);
				if (player.level() == lobbyLevel) {
					double dx = player.getX() - (safe.getX() + 0.5);
					double dz = player.getZ() - (safe.getZ() + 0.5);
					double dy = player.getY() - safe.getY();
					if (dx * dx + dz * dz < 64.0 && Math.abs(dy) < 8.0) {
						it.remove();
						continue;
					}
					if (tick % 20 == 0) {
						player.teleportTo(lobbyLevel, safe.getX() + 0.5, safe.getY(), safe.getZ() + 0.5,
								Set.of(), lobbyYaw(), lobbyPitch(), true);
					}
				} else if (tick % 20 == 0) {
					// The first attempt failed (or the client dropped it). Retry the
					// level change rather than giving up and leaving the player in
					// the old world until the next reconnect.
					teleportToLobbySpawn(player, lobbyLevel, false);
				}
			}
		}
	}

	/** Queues a lobby teleport after the player has been fully added to the server. */
	private void scheduleLobbyTeleport(net.minecraft.server.MinecraftServer server, UUID uuid,
			boolean firstTime, long delayTicks) {		if (server == null || uuid == null) return;
		pendingLobbyTeleports.put(uuid,
				new PendingLobbyTeleport(server.getTickCount() + Math.max(1L, delayTicks), firstTime));
	}

	/** Used by /lobby and other world teleport paths to verify the exact spawn. */
	public void verifyLobbySpawn(ServerPlayer player, long delayTicks) {
		if (player == null) return;
		scheduleLobbyTeleport(player.level().getServer(), player.getUUID(), false, delayTicks);
	}

	private void processPendingLobbyTeleports(net.minecraft.server.MinecraftServer server) {
		long tick = server.getTickCount();
		for (var it = pendingLobbyTeleports.entrySet().iterator(); it.hasNext(); ) {
			var entry = it.next();
			PendingLobbyTeleport pending = entry.getValue();
			if (tick < pending.dueTick()) continue;
			it.remove();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null || player.isRemoved() || !player.isAlive()) continue;
			var wm = ClaimMap.instance() != null ? ClaimMap.instance().worldManager() : null;
			if (wm == null || !wm.hasLobbyWorld()) continue;
			ServerLevel lobby = wm.getLobbyLevel();
			if (lobby == null) continue;

			BlockPos safe = lobbySpawnPos(lobby);
			if (player.level() == lobby) {
				double dx = player.getX() - (safe.getX() + 0.5);
				double dz = player.getZ() - (safe.getZ() + 0.5);
				double dy = player.getY() - safe.getY();
				if (dx * dx + dz * dz < 9.0 && Math.abs(dy) < 6.0) {
					// Already standing at the spawn: still align the view so
					// every lobby entry faces the house. The login mixin drops
					// players exactly here, so the entry notice has to fire on
					// this path too — teleportToLobbySpawn below never runs.
					player.setYRot(lobbyYaw());
					player.setXRot(lobbyPitch());
					sendLobbyEntryNotice(player, pending.firstTime());
					continue;
				}
			}
			teleportToLobbySpawn(player, lobby, pending.firstTime());
			lobbyTeleportRetryUntil.put(entry.getKey(), tick + 200L);
		}
	}

	/** The lobby's configured spawn point, without scanning chunks or adding tickets. */
	private static BlockPos lobbySpawnPos(ServerLevel lobby) {
		if (lobby == null) return BlockPos.ZERO;
		return studio.timeandtime.claimmap.world.WorldManager.LOBBY_SPAWN;
	}

	/** True when the player stands on the lobby spawn block (a direct lobby respawn). */
	private static boolean nearLobbySpawn(ServerPlayer player, BlockPos spawn) {
		double dx = player.getX() - (spawn.getX() + 0.5);
		double dz = player.getZ() - (spawn.getZ() + 0.5);
		double dy = player.getY() - spawn.getY();
		return dx * dx + dz * dz < 0.01 && Math.abs(dy) < 0.01;
	}

	/** Yaw to face when placing a player at the lobby spawn. */
	private static float lobbyYaw() {
		var wm = ClaimMap.instance() != null ? ClaimMap.instance().worldManager() : null;
		return wm != null ? wm.lobbySpawnYaw() : 0f;
	}

	/** Pitch to face when placing a player at the lobby spawn. */
	private static float lobbyPitch() {
		var wm = ClaimMap.instance() != null ? ClaimMap.instance().worldManager() : null;
		return wm != null ? wm.lobbySpawnPitch() : 0f;
	}

	/**
	 * Points the player's respawn at the lobby spawn. Vanilla will then load the
	 * lobby directly when the client asks to respawn, instead of spawning in the
	 * old world first and being moved with a second cross-dimension teleport.
	 */
	private static void setLobbyRespawn(ServerPlayer player, ServerLevel lobby) {
		if (player == null || lobby == null) return;
		// Use the map's fixed spawn point. It is kept loaded by the lobby's
		// PLAYER_SPAWN ticket; scanning for a safe spot here would add another
		// ticket on every join/death.
		BlockPos spawn = lobbySpawnPos(lobby);
		net.minecraft.world.level.storage.LevelData.RespawnData data =
				net.minecraft.world.level.storage.LevelData.RespawnData.of(
						lobby.dimension(), spawn, lobbyYaw(), lobbyPitch());
		player.setRespawnPosition(
				new net.minecraft.server.level.ServerPlayer.RespawnConfig(data, true), false);
	}

	public static void teleportToLobbySpawn(ServerPlayer player, ServerLevel lobby, boolean firstTime) {
		if (player == null || lobby == null || player.isRemoved() || !player.isAlive()) return;
		// Use the same safe spawn calculation as the /lobby command so both
		// paths land on solid ground instead of y=64 (mid-air) or a tree top.
		BlockPos safe = studio.timeandtime.claimmap.world.WorldManager.findSafeLobbySpawn(lobby);
		Vec3 target = new Vec3(safe.getX() + 0.5, safe.getY(), safe.getZ() + 0.5);
		float spawnYaw = lobbyYaw();
		float spawnPitch = lobbyPitch();
		ServerPlayer moved = player;
		if (player.level() != lobby) {
			TeleportTransition transition = new TeleportTransition(lobby, target, Vec3.ZERO,
					spawnYaw, spawnPitch, Set.of(), TeleportTransition.PLACE_PORTAL_TICKET);
			ServerPlayer tp = player.teleport(transition);
			if (tp != null) moved = tp;
		} else {
			player.teleportTo(lobby, target.x, target.y, target.z, Set.of(), spawnYaw, spawnPitch, true);
		}
		setLobbyRespawn(moved, lobby);

		if (!moved.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_ADMIN)) {
			moved.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
		}
		if (ClaimMap.instance() != null && ClaimMap.instance().spawnProtection() != null) {
			ClaimMap.instance().spawnProtection().clearProtection(moved);
		}
		sendLobbyEntryNotice(moved, firstTime);
	}

	/**
	 * The chat notice shown when a player lands in the lobby — on every login
	 * ({@code firstTime} marks the very first join) and on the way back via
	 * {@code /lobby}. Sent from both lobby-entry paths because the login mixin
	 * places the player exactly at the spawn, where the deferred teleport
	 * short-circuits before reaching {@link #teleportToLobbySpawn}.
	 */
	private static void sendLobbyEntryNotice(ServerPlayer player, boolean firstTime) {
		if (player == null) return;
		long now = System.currentTimeMillis();
		Long prev = lastLobbyNoticeAt.get(player.getUUID());
		if (prev != null && now - prev < LOBBY_NOTICE_COOLDOWN_MS) return;
		lastLobbyNoticeAt.put(player.getUUID(), now);
		if (firstTime) {
			player.sendSystemMessage(Component.literal("§a[Lobby] ยินดีต้อนรับสู่เซิร์ฟเวอร์! พิมพ์ §f/main §aเพื่อเดินทางเข้าสู่โลกหลัก"));
		} else {
			player.sendSystemMessage(Component.literal("§a[Lobby] คุณกลับมาที่ Lobby — พิมพ์ §f/main §aเข้าสู่โลกหลัก"));
		}
	}

	public boolean isProtected(UUID uuid) {
		Long until = protectedUntil.get(uuid);
		return until != null && System.currentTimeMillis() < until;
	}

	/**
	 * Whether the join protection covers this particular hit.
	 *
	 * <p>The protection is absolute in the wild, but inside a claim the player
	 * has no access to it must not shield them from that claim's monsters: an
	 * intruder walking through somebody's base was untouchable for 30 seconds,
	 * which is why the spiders guarding a claim never landed a hit. The owner
	 * and their members keep their protection everywhere.
	 */
	private static boolean stillProtectedHere(ServerPlayer player, net.minecraft.world.damagesource.DamageSource source) {
		// There are no claims to carve an exception for any more: the join
		// protection covers the player for its whole window.
		return true;
	}

	public void clearProtection(ServerPlayer player) {
		if (player == null) return;
		protectedUntil.remove(player.getUUID());
		protectionCountdown.remove(player.getUUID());
		player.removeEffect(MobEffects.RESISTANCE);
		player.removeEffect(MobEffects.FIRE_RESISTANCE);
		player.removeEffect(MobEffects.WATER_BREATHING);
	}

	public void grantProtection(ServerPlayer player) {
		if (player == null) return;
		if (studio.timeandtime.claimmap.world.WorldManager.isLobby(player.level())) {
			return;
		}
		if (isProtected(player.getUUID())) {
			return;
		}
		protectedUntil.put(player.getUUID(), System.currentTimeMillis() + (PROTECTION_SECONDS * 1000L));
		// Protection is granted purely through the damage gate
		// (ServerLivingEntityEvents.ALLOW_DAMAGE) plus the per-tick environment
		// guard, so no potion effects are applied. Buffs would show HUD icons and
		// swirl particles that give away a freshly spawned player, and they can be
		// milked away; the gate cannot.
		applyProtectionGuard(player);
		ActionBar.send(player, "§a[ระบบคุ้มครอง] คุณได้รับการคุ้มครองความปลอดภัย 30 วินาที");
		NotifySounds.alert(player);
	}

	/**
	 * Per-tick environment guard for a protected player. Replaces the potion
	 * effects that used to carry the protection: the fire-resistance and
	 * water-breathing buffs are now emulated by clearing fire and refilling the
	 * air supply, while all other damage is already cancelled by the ALLOW_DAMAGE
	 * gate. Runs only on the server thread.
	 */
	private static void applyProtectionGuard(ServerPlayer player) {
		if (player == null) return;
		if (player.getRemainingFireTicks() > 0) {
			player.clearFire();
		}
		int maxAir = player.getMaxAirSupply();
		if (player.getAirSupply() < maxAir) {
			player.setAirSupply(maxAir);
		}
	}

	/** Action-bar line with a shrinking bar and the remaining protection seconds. */
	private static String protectionCountdownText(int secondsLeft) {
		int filled = (int) Math.ceil(secondsLeft * (double) PROTECTION_BAR_SEGMENTS / PROTECTION_SECONDS);
		if (filled > PROTECTION_BAR_SEGMENTS) filled = PROTECTION_BAR_SEGMENTS;
		if (filled < 0) filled = 0;
		StringBuilder bar = new StringBuilder(PROTECTION_BAR_SEGMENTS * 3);
		for (int i = 0; i < PROTECTION_BAR_SEGMENTS; i++) {
			bar.append(i < filled ? "§a|" : "§8|");
		}
		return "§a[ระบบคุ้มครอง] " + bar + " §fเหลืออีก §e" + secondsLeft + "§f วินาที";
	}

	public void randomSpawnPlayer(ServerPlayer player, ServerLevel level, boolean firstJoin) {
		BlockPos safePos = findSafeSpawnLocation(level, -RANGE, RANGE, -RANGE, RANGE);
		Vec3 target = new Vec3(safePos.getX() + 0.5, safePos.getY(), safePos.getZ() + 0.5);
		ServerPlayer moved = player;
		if (player.level() != level) {
			TeleportTransition transition = new TeleportTransition(level, target, Vec3.ZERO,
					player.getYRot(), player.getXRot(), Set.of(), TeleportTransition.PLACE_PORTAL_TICKET);
			ServerPlayer tp = player.teleport(transition);
			if (tp != null) moved = tp;
		} else {
			player.teleportTo(level, target.x, target.y, target.z, Set.of(), player.getYRot(), player.getXRot(), true);
		}

		if (firstJoin) {
			moved.sendSystemMessage(Component.literal("§6[จุดเกิดสุ่ม] ยินดีต้อนรับ! คุณเกิดที่พิกัด X: " + safePos.getX() + ", Z: " + safePos.getZ()));
		} else {
			moved.sendSystemMessage(Component.literal("§6[จุดเกิดสุ่ม] ไม่มีจุดเกิดเตียง คุณได้เกิดใหม่ที่พิกัด X: " + safePos.getX() + ", Z: " + safePos.getZ()));
		}

		grantProtection(moved);
	}

	/**
	 * Random safe position in the box, or {@code null} when no suitable spot was
	 * found. Unlike {@link #findSafeSpawnLocation(ServerLevel, int, int, int, int)}
	 * this never falls back to the world spawn, so callers (the duel arena) can
	 * keep retrying and never place a fight on top of the spawn.
	 */
	public static BlockPos findRandomSafeLocation(ServerLevel level, int minX, int maxX, int minZ, int maxZ) {
		RandomSource rnd = level.getRandom();
		// 128 tries, not 40: every rejected spot (ocean, snow cover, a chunk that
		// would not load in time) eats one, and exhausting the loop used to send
		// the player to the world spawn at (0, y, 0) — which reads as "the random
		// drop always lands near the same original spot".
		for (int attempt = 0; attempt < 128; attempt++) {
			int rx = minX + rnd.nextInt(maxX - minX + 1);
			int rz = minZ + rnd.nextInt(maxZ - minZ + 1);

			int cx = rx >> 4;
			int cz = rz >> 4;
			// Force-load only for this read. A PLAYER_SPAWN ticket would pin the
			// chunk for the whole server lifetime and, run from the duel-arena
			// search (up to 40 attempts per call), leak loaded chunks over time.
			ChunkAccess chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, true);
			if (chunk == null) continue;

			int surfaceY = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, rx & 15, rz & 15);
			if (surfaceY <= level.getMinY() + 5 || surfaceY >= level.getMaxY() - 2) {
				continue;
			}

			BlockPos pGround = new BlockPos(rx, surfaceY, rz);
			BlockState groundState = chunk.getBlockState(pGround);

			if (groundState.is(Blocks.LAVA) || groundState.is(Blocks.FIRE)
					|| groundState.is(Blocks.MAGMA_BLOCK) || groundState.is(Blocks.CACTUS)) {
				continue;
			}
			// Water is a landing, not a miss: stand on the surface and swim.
			// The roll used to be rejected here, which pushed the search back
			// toward the origin every time the box held an ocean.
			if (groundState.is(Blocks.WATER) || groundState.is(Blocks.SEAGRASS)
					|| groundState.is(Blocks.KELP) || groundState.is(Blocks.TALL_SEAGRASS)) {
				return new BlockPos(rx, surfaceY + 1, rz);
			}

			if (!groundState.isSolid()) {
				continue;
			}

			int targetY = surfaceY + 1;
			while (targetY < level.getMaxY() - 2) {
				BlockState feet = chunk.getBlockState(new BlockPos(rx, targetY, rz));
				BlockState head = chunk.getBlockState(new BlockPos(rx, targetY + 1, rz));
				if ((feet.isAir() || !feet.isSolid()) && (head.isAir() || !head.isSolid())
						&& !feet.is(Blocks.LAVA) && !feet.is(Blocks.WATER)) {
					return new BlockPos(rx, targetY, rz);
				}
				targetY++;
			}
		}
		return null;
	}

	public static BlockPos findSafeSpawnLocation(ServerLevel level, int minX, int maxX, int minZ, int maxZ) {
		BlockPos random = findRandomSafeLocation(level, minX, maxX, minZ, maxZ);
		if (random != null) return random;

		// Every strict attempt failed: still take a UNIFORM spot inside the same
		// box, only using the surface height. The old code jumped straight to the
		// world respawn point at (0, y, 0), so a run of bad rolls dumped players
		// on the very same patch near the origin over and over.
		RandomSource rnd = level.getRandom();
		for (int attempt = 0; attempt < 40; attempt++) {
			int rx = minX + rnd.nextInt(maxX - minX + 1);
			int rz = minZ + rnd.nextInt(maxZ - minZ + 1);
			ChunkAccess chunk = level.getChunkSource().getChunk(rx >> 4, rz >> 4, ChunkStatus.FULL, true);
			if (chunk == null) continue;
			int surfaceY = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, rx & 15, rz & 15);
			if (surfaceY <= level.getMinY() + 5 || surfaceY >= level.getMaxY() - 2) continue;
			int y = surfaceY + 1;
			while (y < level.getMaxY() - 2) {
				BlockState feet = chunk.getBlockState(new BlockPos(rx, y, rz));
				if (!feet.isSolid() && !feet.is(Blocks.WATER) && !feet.is(Blocks.LAVA)) break;
				y++;
			}
			return new BlockPos(rx, y, rz);
		}

		// Absolute last resort (the box itself is unusable): world respawn point.
		BlockPos sp = level.getRespawnData().pos();
		if (sp == null) sp = new BlockPos(0, 64, 0);
		int cx = sp.getX() >> 4;
		int cz = sp.getZ() >> 4;
		// Force-load only for this read; see findRandomSafeLocation above.
		ChunkAccess chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, true);
		int fbY = sp.getY();
		if (chunk != null) {
			int surfaceY = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, sp.getX() & 15, sp.getZ() & 15);
			if (surfaceY > level.getMinY() + 5) {
				fbY = Math.max(sp.getY(), surfaceY + 1);
			}
			while (fbY < level.getMaxY() - 2) {
				BlockState feet = chunk.getBlockState(new BlockPos(sp.getX(), fbY, sp.getZ()));
				BlockState head = chunk.getBlockState(new BlockPos(sp.getX(), fbY + 1, sp.getZ()));
				if ((feet.isAir() || !feet.isSolid()) && (head.isAir() || !head.isSolid())) {
					break;
				}
				fbY++;
			}
		}
		return new BlockPos(sp.getX(), fbY, sp.getZ());
	}

	private void load() {
		if (!Files.exists(file)) return;
		try {
			String json = Files.readString(file, StandardCharsets.UTF_8);
			Set<UUID> set = GSON.fromJson(json, new TypeToken<Set<UUID>>(){}.getType());
			if (set != null) {
				synchronized (spawnedPlayers) {
					spawnedPlayers.addAll(set);
				}
			}
		} catch (Exception e) {
			ClaimMap.LOGGER.warn("[timesmp] Could not load spawned-players.json: {}", e.getMessage());
		}
	}

	private void save() {
		try {
			Path parent = file.getParent();
			if (parent != null) Files.createDirectories(parent);
			synchronized (spawnedPlayers) {
				Files.writeString(file, GSON.toJson(spawnedPlayers), StandardCharsets.UTF_8);
			}
		} catch (IOException e) {
			ClaimMap.LOGGER.warn("[timesmp] Could not save spawned-players.json: {}", e.getMessage());
		}
	}
}
