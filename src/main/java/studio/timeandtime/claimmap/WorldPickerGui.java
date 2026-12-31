package studio.timeandtime.claimmap;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import studio.timeandtime.claimmap.world.WorldManager;

/**
 * {@code /wo} — the world picker: a one-row chest listing the main world
 * first, the lobby next, then every managed world under {@code worlds/}.
 * One row is the smallest chest the client can draw, and vanilla centres
 * the chest screen itself, so the menu sits small and in the middle of
 * the screen with no extra layout work.
 *
 * <p>The picker also opens automatically on the first lobby visit of a
 * session (queued from {@link WorldSpawnProtection}), which is how a
 * fresh login moves a player on from the lobby.
 */
public final class WorldPickerGui {
	private WorldPickerGui() {
	}

	/** One selectable entry: the icon shown and what a click runs. */
	private record Entry(ItemStack icon, Runnable action) {
	}

	/** Opens the full picker ({@code /wo}). */
	public static void open(ServerPlayer player) {
		open(player, null);
	}

	/** Opens the picker filtered by {@code query} ({@code /wo <คำค้น>}). */
	public static void open(ServerPlayer player, String query) {
		var map = ClaimMap.instance();
		var wm = map != null ? map.worldManager() : null;
		String q = query == null || query.isBlank()
				? null : query.trim().toLowerCase(Locale.ROOT);
		List<Entry> entries = build(player, wm, q);
		if (entries.isEmpty()) {
			player.sendSystemMessage(Component.literal("§c[เลือกโลก] ไม่พบโลกที่ตรงกับคำค้น §f" + query));
			return;
		}

		int rows = Math.min(6, (entries.size() + 8) / 9);
		// A single row is centred inside the chest screen by vanilla; wider
		// menus start at the top-left like every other GUI on the server.
		int start = rows == 1 ? (9 - entries.size()) / 2 : 0;
		SimpleContainer container = new SimpleContainer(rows * 9);
		Runnable[] bySlot = new Runnable[rows * 9];
		for (int i = 0; i < entries.size(); i++) {
			Entry entry = entries.get(i);
			int slot = start + i;
			container.setItem(slot, entry.icon());
			bySlot[slot] = entry.action();
		}

		VirtualChestMenu.open(player, Component.literal("§0เลือกโลก §7(/wo)"), rows, true,
				container,
				(slot, button, input, sp) -> {
					if (slot >= 0 && slot < bySlot.length && bySlot[slot] != null) {
						// Close first: a deferred teleport does not change level
						// when the player is already in the target, and a level
						// change would close the menu anyway.
						sp.closeContainer();
						bySlot[slot].run();
					}
				},
				(sp, container2) -> { });
	}

	private static List<Entry> build(ServerPlayer player, WorldManager wm, String q) {
		List<Entry> out = new ArrayList<>();

		boolean matchMain = q == null || "main".contains(q);
		if (matchMain) {
			int mainPlayers = wm != null ? wm.mainWorldInfo().players() : 0;
			out.add(new Entry(
					icon(Items.GRASS_BLOCK, "§a§lโลกหลัก",
							List.of(
									Component.literal("§7open world ของเซิร์ฟเวอร์"),
									Component.literal("§7ผู้เล่นในโลก: §f" + mainPlayers),
									Component.literal("§8[คลิก] ไปโลกหลัก"))),
					() -> {
						if (wm != null) wm.teleportToMainWorld(player);
					}));
		}

		boolean matchLobby = q == null || "lobby".contains(q);
		if (matchLobby) {
			out.add(new Entry(
					icon(Items.LODESTONE, "§b§lล็อบบี้",
							List.of(
									Component.literal("§7จุดเริ่มต้นของเซิร์ฟเวอร์"),
									Component.literal("§8[คลิก] กลับล็อบบี้"))),
					() -> {
						var map = ClaimMap.instance();
						if (map != null && map.spawnProtection() != null) {
							map.spawnProtection().verifyLobbySpawn(player, 1L);
							player.sendSystemMessage(Component.literal("§e[Lobby] กำลังส่งคุณกลับล็อบบี้..."));
						}
					}));
		}

		if (wm != null) {
			for (var info : wm.snapshot()) {
				String name = info.name();
				// Covered by the dedicated entries above.
				if ("main".equalsIgnoreCase(name) || "lobby".equalsIgnoreCase(name)) continue;
				if (q != null && !name.toLowerCase(Locale.ROOT).contains(q)) continue;
				String title = "§e§l" + name
						+ (info.loaded() ? "" : " §7(ยังไม่โหลด)")
						+ " §7(ผู้เล่น " + info.players() + ")";
				out.add(new Entry(
						icon(iconFor(name), title,
								List.of(
										Component.literal("§7" + info.folder()),
										Component.literal("§8[คลิก] ไปโลกนี้"))),
						() -> {
							try {
								wm.teleport(name, player.getName().getString());
							} catch (Exception e) {
								player.sendSystemMessage(Component.literal(
										"§c[เลือกโลก] " + (e.getMessage() != null ? e.getMessage() : e)));
							}
						}));
			}
		}
		return out;
	}

	/** Stock vanilla texture per world family; the name and lore carry the meaning. */
	private static net.minecraft.world.item.Item iconFor(String worldName) {
		String n = worldName.toLowerCase(Locale.ROOT);
		if (n.contains("nether")) return Items.NETHER_BRICKS;
		if (n.contains("end")) return Items.END_STONE;
		return Items.ENDER_PEARL;
	}

	private static ItemStack icon(net.minecraft.world.item.Item item, String title, List<Component> lore) {
		ItemStack stack = new ItemStack(item);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(title));
		if (lore != null && !lore.isEmpty()) {
			stack.set(DataComponents.LORE, new ItemLore(lore));
		}
		return stack;
	}
}
