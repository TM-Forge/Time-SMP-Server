package studio.timeandtime.claimmap;

/**
 * Where a dead player comes back.
 *
 * <p>The server used to rewrite every respawn to the lobby, so a bed could never
 * be used and {@code /spawnpoint} did nothing on the main world. The order is
 * now: the bed when there is one, the lobby otherwise:
 *
 * <ol>
 *   <li><b>Bed</b> — a respawn point the player set and that still exists
 *       ({@code ServerPlayer#getRespawnConfig()}). The block itself is not read
 *       here; vanilla already refuses a broken bed and returns
 *       {@code missingRespawnBlock}, which lands in case 2.</li>
 *   <li><b>Lobby</b> — no usable respawn point: always the lobby. The random
 *       main-world drop was removed on purpose — a death without a bed sends
 *       the player back to the lobby, never to a random spot in the open
 *       world (the random drop only survives as the {@code /main} arrival
 *       from the lobby).</li>
 * </ol>
 *
 * <p>Pure decision logic, no Bukkit/Minecraft types, so it can be unit tested.
 */
public final class RespawnChoice {

	public enum Kind {
		/** The vanilla respawn config is usable: spawn at the bed. */
		BED,
		/** No usable respawn point: the lobby spawn. */
		LOBBY
	}

	private RespawnChoice() {
	}

	/**
	 * @param hasRespawnConfig the player has a respawn point (bed / spawnpoint)
	 * @param respawnBlockMissing vanilla flagged the bed as gone
	 *                         ({@code TeleportTransition#missingRespawnBlock()})
	 */
	public static Kind decide(boolean hasRespawnConfig, boolean respawnBlockMissing) {
		if (hasRespawnConfig && !respawnBlockMissing) return Kind.BED;
		return Kind.LOBBY;
	}

	/** Whether the decision means the player stays out of the lobby. */
	public static boolean staysInMainWorld(Kind kind) {
		return kind != Kind.LOBBY;
	}
}
