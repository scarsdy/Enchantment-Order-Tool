package by.scarsdy.enchamentordertool.data;

import java.util.*;

/**
 * Complete enchantment & item table ported directly from iamcal/enchant-order (data.js).
 * Uses Java 25 records and immutable collections.
 */
public final class EnchantmentData {

	public record EnchantDef(
		int bitIndex,
		String id,
		String displayName,
		int levelMax,
		int weight,
		Set<String> incompatible,
		Set<String> items
	) {
		public long mask() {
			return 1L << bitIndex;
		}
	}

	public record ItemDef(String id, String displayName, String minecraftItemId) {}

	public static final List<ItemDef> ITEMS = List.of(
			// Armor & wearables
			new ItemDef("helmet", "Helmet", "minecraft:diamond_helmet"),
			new ItemDef("chestplate", "Chestplate", "minecraft:diamond_chestplate"),
			new ItemDef("leggings", "Leggings", "minecraft:diamond_leggings"),
			new ItemDef("boots", "Boots", "minecraft:diamond_boots"),
			new ItemDef("turtle_shell", "Turtle Shell", "minecraft:turtle_helmet"),
			new ItemDef("elytra", "Elytra", "minecraft:elytra"),

			// Tools
			new ItemDef("pickaxe", "Pickaxe", "minecraft:diamond_pickaxe"),
			new ItemDef("axe", "Axe", "minecraft:diamond_axe"),
			new ItemDef("shovel", "Shovel", "minecraft:diamond_shovel"),
			new ItemDef("hoe", "Hoe", "minecraft:diamond_hoe"),
			new ItemDef("shears", "Shears", "minecraft:shears"),
			new ItemDef("flint_and_steel", "Flint & Steel", "minecraft:flint_and_steel"),
			new ItemDef("brush", "Brush", "minecraft:brush"),
			new ItemDef("fishing_rod", "Fishing Rod", "minecraft:fishing_rod"),
			
			// Weapons & combat
			new ItemDef("sword", "Sword", "minecraft:diamond_sword"),
			new ItemDef("mace", "Mace", "minecraft:mace"),
			new ItemDef("spear", "Spear", "minecraft:diamond_spear"),
			new ItemDef("trident", "Trident", "minecraft:trident"),
			new ItemDef("bow", "Bow", "minecraft:bow"),
			new ItemDef("crossbow", "Crossbow", "minecraft:crossbow"),
			new ItemDef("shield", "Shield", "minecraft:shield"),

			// Utility & book
			new ItemDef("pumpkin", "Carved Pumpkin", "minecraft:carved_pumpkin"),
			new ItemDef("carrot_on_a_stick", "Carrot on a Stick", "minecraft:carrot_on_a_stick"),
			new ItemDef("warped_fungus_on_a_stick", "Warped Fungus Stick", "minecraft:warped_fungus_on_a_stick"),
			new ItemDef("book", "Enchanted Book", "minecraft:enchanted_book")
		);

	private static final Set<String> ARMOR = Set.of("helmet", "chestplate", "leggings", "boots", "turtle_shell");
	private static final Set<String> ALL_DURABLE = Set.of(
		"helmet", "chestplate", "leggings", "boots", "pickaxe", "shovel", "axe", "sword", "hoe",
		"brush", "fishing_rod", "bow", "shears", "flint_and_steel", "carrot_on_a_stick",
		"warped_fungus_on_a_stick", "shield", "elytra", "trident", "turtle_shell", "crossbow",
		"mace", "spear"
	);
	private static final Set<String> ALL_CURSE_VANISH = Set.of(
		"helmet", "chestplate", "leggings", "boots", "pickaxe", "shovel", "axe", "sword", "hoe",
		"brush", "fishing_rod", "bow", "shears", "flint_and_steel", "carrot_on_a_stick",
		"warped_fungus_on_a_stick", "shield", "elytra", "pumpkin", "trident", "turtle_shell",
		"crossbow", "mace", "spear"
	);

	private static EnchantDef def(int idx, String id, String name, int maxLvl, int weight,
	                              Set<String> incompat, Set<String> items) {
		return new EnchantDef(idx, id, name, maxLvl, weight, incompat, items);
	}

	public static final List<EnchantDef> ENCHANTMENTS = List.of(
		def(0,  "protection", "Protection", 4, 1,
			Set.of("blast_protection", "fire_protection", "projectile_protection"), ARMOR),
		def(1,  "aqua_affinity", "Aqua Affinity", 1, 2, Set.of(),
			Set.of("helmet", "turtle_shell")),
		def(2,  "bane_of_arthropods", "Bane of Arthropods", 5, 1,
			Set.of("smite", "sharpness", "density", "breach"), Set.of("sword", "axe", "mace", "spear")),
		def(3,  "blast_protection", "Blast Protection", 4, 2,
			Set.of("fire_protection", "protection", "projectile_protection"), ARMOR),
		def(4,  "channeling", "Channeling", 1, 4, Set.of("riptide"), Set.of("trident")),
		def(5,  "depth_strider", "Depth Strider", 3, 2, Set.of("frost_walker"), Set.of("boots")),
		def(6,  "efficiency", "Efficiency", 5, 1, Set.of(),
			Set.of("pickaxe", "shovel", "axe", "hoe", "shears")),
		def(7,  "feather_falling", "Feather Falling", 4, 1, Set.of(), Set.of("boots")),
		def(8,  "fire_aspect", "Fire Aspect", 2, 2, Set.of(), Set.of("sword", "mace", "spear")),
		def(9,  "fire_protection", "Fire Protection", 4, 1,
			Set.of("blast_protection", "protection", "projectile_protection"), ARMOR),
		def(10, "flame", "Flame", 1, 2, Set.of(), Set.of("bow")),
		def(11, "fortune", "Fortune", 3, 2, Set.of("silk_touch"),
			Set.of("pickaxe", "shovel", "axe", "hoe")),
		def(12, "frost_walker", "Frost Walker", 2, 2, Set.of("depth_strider"), Set.of("boots")),
		def(13, "impaling", "Impaling", 5, 2, Set.of(), Set.of("trident")),
		def(14, "infinity", "Infinity", 1, 4, Set.of("mending"), Set.of("bow")),
		def(15, "knockback", "Knockback", 2, 1, Set.of(), Set.of("sword", "spear")),
		def(16, "looting", "Looting", 3, 2, Set.of(), Set.of("sword", "spear")),
		def(17, "loyalty", "Loyalty", 3, 1, Set.of("riptide"), Set.of("trident")),
		def(18, "luck_of_the_sea", "Luck of the Sea", 3, 2, Set.of(), Set.of("fishing_rod")),
		def(19, "lunge", "Lunge", 3, 1, Set.of(), Set.of("spear")),
		def(20, "lure", "Lure", 3, 2, Set.of(), Set.of("fishing_rod")),
		def(21, "mending", "Mending", 1, 2, Set.of("infinity"), ALL_DURABLE),
		def(22, "multishot", "Multishot", 1, 2, Set.of("piercing"), Set.of("crossbow")),
		def(23, "piercing", "Piercing", 4, 1, Set.of("multishot"), Set.of("crossbow")),
		def(24, "power", "Power", 5, 1, Set.of(), Set.of("bow")),
		def(25, "projectile_protection", "Projectile Protection", 4, 1,
			Set.of("protection", "blast_protection", "fire_protection"), ARMOR),
		def(26, "punch", "Punch", 2, 2, Set.of(), Set.of("bow")),
		def(27, "quick_charge", "Quick Charge", 3, 1, Set.of(), Set.of("crossbow")),
		def(28, "respiration", "Respiration", 3, 2, Set.of(), Set.of("helmet", "turtle_shell")),
		def(29, "riptide", "Riptide", 3, 2, Set.of("channeling", "loyalty"), Set.of("trident")),
		def(30, "sharpness", "Sharpness", 5, 1,
			Set.of("bane_of_arthropods", "smite"), Set.of("sword", "axe", "spear")),
		def(31, "silk_touch", "Silk Touch", 1, 4, Set.of("fortune"),
			Set.of("pickaxe", "shovel", "axe", "hoe")),
		def(32, "smite", "Smite", 5, 1,
			Set.of("bane_of_arthropods", "sharpness", "density", "breach"), Set.of("sword", "axe", "mace", "spear")),
		def(33, "soul_speed", "Soul Speed", 3, 4, Set.of(), Set.of("boots")),
		def(34, "sweeping", "Sweeping Edge", 3, 2, Set.of(), Set.of("sword")),
		def(35, "swift_sneak", "Swift Sneak", 3, 4, Set.of(), Set.of("leggings")),
		def(36, "thorns", "Thorns", 3, 4, Set.of(), ARMOR),
		def(37, "unbreaking", "Unbreaking", 3, 1, Set.of(), ALL_DURABLE),
		def(38, "binding_curse", "Curse of Binding", 1, 4, Set.of(),
			Set.of("helmet", "chestplate", "leggings", "boots", "elytra", "pumpkin", "turtle_shell")),
		def(39, "vanishing_curse", "Curse of Vanishing", 1, 4, Set.of(), ALL_CURSE_VANISH),
		def(40, "density", "Density", 5, 1,
			Set.of("breach", "smite", "bane_of_arthropods"), Set.of("mace")),
		def(41, "breach", "Breach", 4, 2,
			Set.of("density", "smite", "bane_of_arthropods"), Set.of("mace")),
		def(42, "wind_burst", "Wind Burst", 3, 2, Set.of(), Set.of("mace"))
	);

	private static final Map<String, EnchantDef> BY_ID;
	private static final Map<String, ItemDef> ITEMS_BY_ID;

	static {
		Map<String, EnchantDef> map = new HashMap<>();
		for (EnchantDef e : ENCHANTMENTS) map.put(e.id(), e);
		BY_ID = Collections.unmodifiableMap(map);

		Map<String, ItemDef> imap = new HashMap<>();
		for (ItemDef i : ITEMS) imap.put(i.id(), i);
		ITEMS_BY_ID = Collections.unmodifiableMap(imap);
	}

	public static Optional<EnchantDef> getEnchant(String id) {
		return Optional.ofNullable(BY_ID.get(id));
	}

	public static Optional<ItemDef> getItem(String id) {
		return Optional.ofNullable(ITEMS_BY_ID.get(id));
	}

	public static List<EnchantDef> getCompatibleEnchants(String itemId, boolean includeAll) {
		List<EnchantDef> result = new ArrayList<>();
		if (includeAll || "book".equals(itemId)) {
			result.addAll(ENCHANTMENTS);
		} else {
			for (EnchantDef e : ENCHANTMENTS) {
				if (e.items().contains(itemId)) {
					result.add(e);
				}
			}
		}
		result.sort(Comparator.comparing(EnchantDef::displayName, String.CASE_INSENSITIVE_ORDER));
		return result;
	}

	public static boolean areIncompatible(String idA, String idB) {
		EnchantDef a = BY_ID.get(idA);
		EnchantDef b = BY_ID.get(idB);
		if (a == null || b == null) return false;
		return a.incompatible().contains(idB) || b.incompatible().contains(idA);
	}

	public static String toRoman(int level) {
		return switch (level) {
			case 1 -> "I";
			case 2 -> "II";
			case 3 -> "III";
			case 4 -> "IV";
			case 5 -> "V";
			default -> String.valueOf(level);
		};
	}

	private EnchantmentData() {}
}
