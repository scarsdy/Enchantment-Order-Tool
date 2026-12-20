package by.scarsdy.enchantmentordertool.client.scanner;

import by.scarsdy.enchantmentordertool.data.EnchantmentData;
import by.scarsdy.enchantmentordertool.data.EnchantmentData.EnchantDef;
import by.scarsdy.enchantmentordertool.data.EnchantmentData.ItemDef;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;

public final class InventoryScanner {

  private record TagMapping(TagKey<Item> tag, String itemId) {}

  private record ItemCandidate(
      String itemId, Map<String, Integer> enchants, int repairCost, int priorityOrder) {}

  private static final List<TagMapping> TAG_MAPPINGS =
      List.of(
          new TagMapping(ItemTags.SWORDS, "sword"),
          new TagMapping(ItemTags.PICKAXES, "pickaxe"),
          new TagMapping(ItemTags.AXES, "axe"),
          new TagMapping(ItemTags.SHOVELS, "shovel"),
          new TagMapping(ItemTags.HOES, "hoe"),
          new TagMapping(ItemTags.SPEARS, "spear"),
          new TagMapping(ItemTags.HEAD_ARMOR, "helmet"),
          new TagMapping(ItemTags.CHEST_ARMOR, "chestplate"),
          new TagMapping(ItemTags.LEG_ARMOR, "leggings"),
          new TagMapping(ItemTags.FOOT_ARMOR, "boots"));

  private static final Map<Item, String> DIRECT_ITEM_MAPPINGS =
      Map.ofEntries(
          Map.entry(Items.BOW, "bow"),
          Map.entry(Items.CROSSBOW, "crossbow"),
          Map.entry(Items.TRIDENT, "trident"),
          Map.entry(Items.MACE, "mace"),
          Map.entry(Items.ELYTRA, "elytra"),
          Map.entry(Items.SHIELD, "shield"),
          Map.entry(Items.FISHING_ROD, "fishing_rod"),
          Map.entry(Items.SHEARS, "shears"),
          Map.entry(Items.FLINT_AND_STEEL, "flint_and_steel"),
          Map.entry(Items.BRUSH, "brush"),
          Map.entry(Items.CARROT_ON_A_STICK, "carrot_on_a_stick"),
          Map.entry(Items.WARPED_FUNGUS_ON_A_STICK, "warped_fungus_on_a_stick"),
          Map.entry(Items.CARVED_PUMPKIN, "pumpkin"));

  public record ScanSnapshot(
      String detectedItemId,
      Map<String, Integer> itemEnchants,
      int itemRepairCost,
      Map<String, Integer> bookEnchants,
      Map<String, Integer> bookRepairCosts,
      int playerExperienceLevel,
      int scannedBookCount) {}

  private InventoryScanner() {}

  public static ScanSnapshot scan(Minecraft client) {
    LocalPlayer player = client.player;
    if (player == null) {
      return new ScanSnapshot(null, Map.of(), 0, Map.of(), Map.of(), 0, 0);
    }

    List<ItemCandidate> candidates = new ArrayList<>();
    Map<String, Integer> bookEnchants = new LinkedHashMap<>();
    Map<String, Integer> bookRepairCosts = new LinkedHashMap<>();
    int scannedBooks = 0;

    ItemStack mainHand = player.getMainHandItem();
    String mainHandId = resolveEnchantableItemId(mainHand);
    if (mainHandId != null) {
      Map<String, Integer> enchants = new LinkedHashMap<>();
      collectEnchants(mainHand, enchants);
      int repairCost = mainHand.getOrDefault(DataComponents.REPAIR_COST, 0);
      candidates.add(new ItemCandidate(mainHandId, enchants, repairCost, 0));
    }

    Inventory inventory = player.getInventory();
    for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
      ItemStack stack = inventory.getItem(slot);
      if (stack.isEmpty()) continue;

      if (stack.is(Items.ENCHANTED_BOOK)) {
        scannedBooks++;
        collectBookEnchants(stack, bookEnchants, bookRepairCosts);
        continue;
      }

      if (stack == mainHand) continue;

      String candidateId = resolveEnchantableItemId(stack);
      if (candidateId != null) {
        Map<String, Integer> enchants = new LinkedHashMap<>();
        collectEnchants(stack, enchants);
        int repairCost = stack.getOrDefault(DataComponents.REPAIR_COST, 0);
        candidates.add(new ItemCandidate(candidateId, enchants, repairCost, slot + 1));
      }
    }

    ItemCandidate selected = pickBestCandidate(candidates, bookEnchants);
    if (selected != null) {
      return new ScanSnapshot(
          selected.itemId(),
          Map.copyOf(selected.enchants()),
          selected.repairCost(),
          Map.copyOf(bookEnchants),
          Map.copyOf(bookRepairCosts),
          player.experienceLevel,
          scannedBooks);
    }

    String fallbackItem = scannedBooks >= 2 ? "book" : null;
    return new ScanSnapshot(
        fallbackItem,
        Map.of(),
        0,
        Map.copyOf(bookEnchants),
        Map.copyOf(bookRepairCosts),
        player.experienceLevel,
        scannedBooks);
  }

  private static ItemCandidate pickBestCandidate(
      List<ItemCandidate> candidates, Map<String, Integer> bookEnchants) {
    if (candidates.isEmpty()) return null;

    ItemCandidate best = null;
    int bestUsefulBooks = -1;
    boolean bestInProgress = false;

    for (ItemCandidate candidate : candidates) {
      int usefulBooks = countUsefulBooks(candidate, bookEnchants);
      boolean inProgress = !candidate.enchants().isEmpty() && usefulBooks > 0;

      if (best == null) {
        best = candidate;
        bestUsefulBooks = usefulBooks;
        bestInProgress = inProgress;
        continue;
      }

      // 1. Prioritize items that are already enchanted and still have useful books available.
      if (inProgress != bestInProgress) {
        if (inProgress) {
          best = candidate;
          bestUsefulBooks = usefulBooks;
          bestInProgress = true;
        }
        continue;
      }

      // 2. If both have the same status, prioritize the item that can use more useful books.
      if (usefulBooks > bestUsefulBooks) {
        best = candidate;
        bestUsefulBooks = usefulBooks;
        bestInProgress = inProgress;
      } else if (usefulBooks == bestUsefulBooks) {
        // 3. If both have 0 useful books, prefer unenchanted items over fully enchanted ones.
        if (usefulBooks == 0 && candidate.enchants().size() != best.enchants().size()) {
          if (candidate.enchants().size() < best.enchants().size()) {
            best = candidate;
          }
        } else if (candidate.priorityOrder() < best.priorityOrder()) {
          best = candidate;
        }
      }
    }
    return best;
  }

  private static int countUsefulBooks(ItemCandidate candidate, Map<String, Integer> bookEnchants) {
    if (bookEnchants.isEmpty()) return 0;

    List<String> acceptedBookIds = new ArrayList<>();
    for (Map.Entry<String, Integer> book : bookEnchants.entrySet()) {
      String enchantId = book.getKey();
      EnchantDef def = EnchantmentData.getEnchant(enchantId).orElse(null);
      if (def == null || !def.items().contains(candidate.itemId())) continue;
      if (conflictsWithExisting(enchantId, candidate.enchants().keySet())) continue;
      // Match applyScan's selection order so mutually exclusive books aren't double-counted.
      if (conflictsWithExisting(enchantId, acceptedBookIds)) continue;

      int existingLevel = candidate.enchants().getOrDefault(enchantId, 0);
      int bookLevel = book.getValue();
      boolean canUpgrade = bookLevel == existingLevel && existingLevel < def.levelMax();
      if (bookLevel > existingLevel || canUpgrade) {
        acceptedBookIds.add(enchantId);
      }
    }
    return acceptedBookIds.size();
  }

  private static boolean conflictsWithExisting(String candidateId, Iterable<String> existingIds) {
    for (String existingId : existingIds) {
      if (EnchantmentData.areIncompatible(existingId, candidateId)) {
        return true;
      }
    }
    return false;
  }

  private static void collectEnchants(ItemStack stack, Map<String, Integer> target) {
    if (stack.isEmpty()) return;

    ItemEnchantments enchants = EnchantmentHelper.getEnchantmentsForCrafting(stack);
    for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchants.entrySet()) {
      String enchantId =
          entry.getKey().unwrapKey().map(key -> key.identifier().getPath()).orElse(null);
      if (enchantId == null) continue;

      EnchantDef def = EnchantmentData.getEnchant(enchantId).orElse(null);
      if (def == null) continue;

      int clampedLevel = Math.max(1, Math.min(entry.getIntValue(), def.levelMax()));
      target.merge(enchantId, clampedLevel, Math::max);
    }
  }

  private static void collectBookEnchants(
      ItemStack stack, Map<String, Integer> targetLevels, Map<String, Integer> targetRepairCosts) {
    if (stack.isEmpty()) return;

    int repairCost = Math.max(0, stack.getOrDefault(DataComponents.REPAIR_COST, 0));
    ItemEnchantments enchants = EnchantmentHelper.getEnchantmentsForCrafting(stack);
    for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchants.entrySet()) {
      String enchantId =
          entry.getKey().unwrapKey().map(key -> key.identifier().getPath()).orElse(null);
      if (enchantId == null) continue;

      EnchantDef def = EnchantmentData.getEnchant(enchantId).orElse(null);
      if (def == null) continue;

      int clampedLevel = Math.max(1, Math.min(entry.getIntValue(), def.levelMax()));
      Integer previousLevel = targetLevels.get(enchantId);
      if (previousLevel == null || clampedLevel > previousLevel) {
        targetLevels.put(enchantId, clampedLevel);
        targetRepairCosts.put(enchantId, repairCost);
      } else if (clampedLevel == previousLevel) {
        targetRepairCosts.merge(enchantId, repairCost, Math::min);
      }
    }
  }

  public static String resolveEnchantableItemId(ItemStack stack) {
    if (stack.isEmpty() || stack.is(Items.BOOK) || stack.is(Items.ENCHANTED_BOOK)) {
      return null;
    }

    String directId = DIRECT_ITEM_MAPPINGS.get(stack.getItem());
    if (directId != null && EnchantmentData.getItem(directId).isPresent()) {
      return directId;
    }

    for (TagMapping mapping : TAG_MAPPINGS) {
      if (stack.is(mapping.tag()) && EnchantmentData.getItem(mapping.itemId()).isPresent()) {
        return mapping.itemId();
      }
    }

    String registryId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    for (ItemDef itemDef : EnchantmentData.ITEMS) {
      if (itemDef.minecraftItemId().equals(registryId)) {
        return itemDef.id();
      }
    }

    return null;
  }

  public static int repairCostToWork(int repairCost) {
    if (repairCost <= 0) {
      return 0;
    }
    long adjusted = (long) repairCost + 1L;
    return 63 - Long.numberOfLeadingZeros(adjusted);
  }
}
