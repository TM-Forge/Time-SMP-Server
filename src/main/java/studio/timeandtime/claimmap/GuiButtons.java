package studio.timeandtime.claimmap;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

public final class GuiButtons {
	private GuiButtons() {}

	public static final String CART = "cart";
	public static final String TAG = "tag";
	public static final String MAP = "map";
	public static final String BACK = "back";
	public static final String NEXT = "next";
	public static final String GAVEL = "gavel";
	public static final String PARCEL = "parcel";
	public static final String GEAR = "gear";
	public static final String COIN = "coin";
	public static final String CHAT = "chat";
	public static final String NAV_NORTH = "nav_north";
	public static final String NAV_SOUTH = "nav_south";
	public static final String NAV_WEST = "nav_west";
	public static final String NAV_EAST = "nav_east";
	public static final String NAV_CENTER = "nav_center";
	public static final String WARP = "warp";
	public static final String ABANDON = "abandon";
	public static final String BRAND = "brand";
	public static final String HELP = "help";
	public static final String SERVER_SHOP = "server_shop";
	public static final String SWORD = "sword";

	public static ItemStack button(String buttonId, Component title, List<Component> lore) {
		ItemStack stack = new ItemStack(iconFor(buttonId));
		stack.set(DataComponents.CUSTOM_NAME, title);
		if (lore != null && !lore.isEmpty()) {
			stack.set(DataComponents.LORE, new ItemLore(lore));
		}
		return stack;
	}

	/**
	 * Vanilla item shown for a button. The resource pack is gone (clients
	 * download nothing), so every button uses a stock item texture; the
	 * button's name and lore carry the actual meaning.
	 */
	private static net.minecraft.world.item.Item iconFor(String buttonId) {
		return switch (buttonId) {
			case CART -> Items.MINECART;
			case TAG -> Items.NAME_TAG;
			case MAP -> Items.FILLED_MAP;
			case BACK -> Items.ARROW;
			case NEXT -> Items.SPECTRAL_ARROW;
			case GAVEL -> Items.BELL;
			case PARCEL -> Items.BUNDLE;
			case GEAR -> Items.COMPARATOR;
			case COIN -> Items.EMERALD;
			case CHAT -> Items.WRITABLE_BOOK;
			case NAV_NORTH -> Items.LODESTONE;
			case NAV_SOUTH -> Items.RECOVERY_COMPASS;
			case NAV_WEST -> Items.CLOCK;
			case NAV_EAST -> Items.ENDER_EYE;
			case NAV_CENTER -> Items.COMPASS;
			case WARP -> Items.ENDER_PEARL;
			case ABANDON -> Items.BARRIER;
			case BRAND -> Items.PAINTING;
			case HELP -> Items.BOOK;
			case SERVER_SHOP -> Items.CHEST;
			case SWORD -> Items.IRON_SWORD;
			case "duel" -> Items.DIAMOND_SWORD;
			// Unknown ids keep the historical paper fallback.
			default -> Items.PAPER;
		};
	}

	public static ItemStack button(String buttonId, String title, List<String> lore) {
		List<Component> loreComp = new java.util.ArrayList<>();
		if (lore != null) {
			for (String line : lore) {
				loreComp.add(Component.literal(line));
			}
		}
		return button(buttonId, Component.literal(title), loreComp);
	}
}
