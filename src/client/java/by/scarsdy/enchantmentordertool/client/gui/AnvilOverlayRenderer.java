package by.scarsdy.enchantmentordertool.client.gui;

import by.scarsdy.enchantmentordertool.client.scanner.InventoryScanner;
import by.scarsdy.enchantmentordertool.client.state.PlannerState;
import by.scarsdy.enchantmentordertool.data.EnchantmentData;
import by.scarsdy.enchantmentordertool.optimizer.EnchantmentEntry;
import by.scarsdy.enchantmentordertool.optimizer.MergeStep;
import by.scarsdy.enchantmentordertool.optimizer.OptimizationResult;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;

public final class AnvilOverlayRenderer {

  private static final int ANVIL_GUI_WIDTH = 176;
  private static final int ANVIL_GUI_HEIGHT = 166;
  private static final int LEFT_HIGHLIGHT_FILL = 0x3338BDF8;
  private static final int RIGHT_HIGHLIGHT_FILL = 0x3334D399;
  private static final int WRONG_SLOT_FILL = 0x33EF4444;
  private static final ItemStack ENCHANTED_BOOK_ICON = new ItemStack(Items.ENCHANTED_BOOK);

  private static String cachedItemId = null;
  private static ItemStack cachedItemIcon = new ItemStack(Items.DIAMOND_SWORD);

  private AnvilOverlayRenderer() {}

  public static void render(AnvilScreen screen, GuiGraphicsExtractor g) {
    PlannerState state = PlannerState.get();
    OptimizationResult plan = state.lastResult;
    if (plan == null || !plan.success() || plan.steps().isEmpty()) {
      return;
    }

    MergeStep currentStep = findNextPendingStep(state, plan);
    if (currentStep == null) {
      return;
    }

    Minecraft client = Minecraft.getInstance();
    Font font = client.font;
    int guiLeft = (screen.width - ANVIL_GUI_WIDTH) / 2;
    int guiTop = (screen.height - ANVIL_GUI_HEIGHT) / 2;

    highlightMatchingSlots(g, screen.getMenu(), currentStep, state.selectedItemId, guiLeft, guiTop);
    drawStepCard(
        g,
        client,
        font,
        screen.width,
        guiLeft,
        guiTop,
        currentStep,
        plan.steps().size(),
        state.selectedItemId);
  }

  private static void highlightMatchingSlots(
      GuiGraphicsExtractor g,
      AnvilMenu menu,
      MergeStep step,
      String selectedItemId,
      int guiLeft,
      int guiTop) {
    ItemStack anvilLeft = menu.getSlot(0).getItem();
    ItemStack anvilRight = menu.getSlot(1).getItem();

    boolean leftEmpty = anvilLeft.isEmpty();
    boolean rightEmpty = anvilRight.isEmpty();
    boolean leftValid =
        leftEmpty
            || matchesStack(anvilLeft, step.leftIsBook(), step.leftEnchants(), selectedItemId);
    boolean rightValid =
        rightEmpty
            || matchesStack(anvilRight, step.rightIsBook(), step.rightEnchants(), selectedItemId);

    if (!leftValid) {
      drawSlotHighlight(
          g,
          guiLeft + menu.getSlot(0).x,
          guiTop + menu.getSlot(0).y,
          WRONG_SLOT_FILL,
          Theme.DANGER);
    }
    if (!rightValid) {
      drawSlotHighlight(
          g,
          guiLeft + menu.getSlot(1).x,
          guiTop + menu.getSlot(1).y,
          WRONG_SLOT_FILL,
          Theme.DANGER);
    }

    // Do not guide the player to fill the other anvil slot while an incorrect item is placed.
    if (!leftValid || !rightValid) {
      return;
    }

    Slot leftMatch = null;
    Slot rightMatch = null;

    if (leftEmpty) {
      leftMatch =
          findInventorySlot(menu, step.leftIsBook(), step.leftEnchants(), selectedItemId, null);
    }
    if (rightEmpty) {
      rightMatch =
          findInventorySlot(
              menu, step.rightIsBook(), step.rightEnchants(), selectedItemId, leftMatch);
    }

    if (leftMatch != null) {
      drawSlotHighlight(
          g, guiLeft + leftMatch.x, guiTop + leftMatch.y, LEFT_HIGHLIGHT_FILL, Theme.CYAN);
      drawSlotHighlight(
          g,
          guiLeft + menu.getSlot(0).x,
          guiTop + menu.getSlot(0).y,
          LEFT_HIGHLIGHT_FILL,
          Theme.CYAN);
    }

    if (rightMatch != null) {
      drawSlotHighlight(
          g, guiLeft + rightMatch.x, guiTop + rightMatch.y, RIGHT_HIGHLIGHT_FILL, Theme.EMERALD);
      drawSlotHighlight(
          g,
          guiLeft + menu.getSlot(1).x,
          guiTop + menu.getSlot(1).y,
          RIGHT_HIGHLIGHT_FILL,
          Theme.EMERALD);
    }
  }

  private static void drawStepCard(
      GuiGraphicsExtractor g,
      Minecraft client,
      Font font,
      int screenWidth,
      int guiLeft,
      int guiTop,
      MergeStep step,
      int totalSteps,
      String selectedItemId) {
    int cardW = 152;
    int cardX = guiLeft + ANVIL_GUI_WIDTH + 4;
    if (cardX + cardW > screenWidth - 4) {
      cardX = Math.max(4, guiLeft - cardW - 4);
    }
    int cardY = guiTop + 28;
    int cardH = 74;

    Theme.drawElevatedCard(g, cardX, cardY, cardW, cardH, Theme.CARD_BG, Theme.AMETHYST);

    Component stepTxt =
        Component.translatable(
            "gui.enchantment-order-tool.overlay.step", step.stepNumber(), totalSteps);
    g.text(font, stepTxt, cardX + 8, cardY + 7, Theme.TEXT_PRIMARY);

    int playerLevels = client.player != null ? client.player.experienceLevel : 0;
    boolean enoughXp = playerLevels >= step.levelCost();
    Component costTxt =
        Component.translatable("gui.enchantment-order-tool.overlay.cost", step.levelCost());
    int costW = font.width(costTxt) + 8;
    int costColor = enoughXp ? Theme.EMERALD : Theme.AMBER;
    Theme.drawPill(g, cardX + cardW - costW - 7, cardY + 5, costW, 13, Theme.SLOT_BG, costColor);
    g.text(font, costTxt, cardX + cardW - costW - 3, cardY + 8, costColor);

    ItemStack targetIcon = resolveIcon(selectedItemId);
    ItemStack leftIcon = step.leftIsBook() ? ENCHANTED_BOOK_ICON : targetIcon;
    ItemStack rightIcon = step.rightIsBook() ? ENCHANTED_BOOK_ICON : targetIcon;
    int iconY = cardY + 21;
    g.item(leftIcon, cardX + 10, iconY);
    g.text(font, "+", cardX + 30, iconY + 4, Theme.TEXT_MUTED);
    g.item(rightIcon, cardX + 39, iconY);
    g.text(font, "→", cardX + 59, iconY + 4, Theme.CYAN);
    g.item(leftIcon, cardX + 71, iconY);

    int maxTextW = cardW - 22;
    g.fill(cardX + 8, cardY + 44, cardX + 11, cardY + 51, Theme.CYAN);
    g.text(
        font,
        font.plainSubstrByWidth(step.leftLabel(), maxTextW),
        cardX + 15,
        cardY + 44,
        Theme.TEXT_SECONDARY);

    g.fill(cardX + 8, cardY + 57, cardX + 11, cardY + 64, Theme.EMERALD);
    g.text(
        font,
        font.plainSubstrByWidth(step.rightLabel(), maxTextW),
        cardX + 15,
        cardY + 57,
        Theme.TEXT_SECONDARY);
  }

  private static Slot findInventorySlot(
      AnvilMenu menu,
      boolean isBook,
      Set<EnchantmentEntry> expectedEnchants,
      String selectedItemId,
      Slot excluded) {
    Slot bestSlot = null;
    int bestRepairCost = Integer.MAX_VALUE;

    // Slots 0, 1, and 2 belong to the anvil itself; slots starting at 3 belong to the player's
    // inventory.
    for (int i = 3; i < menu.slots.size(); i++) {
      Slot slot = menu.slots.get(i);
      if (slot == excluded || !slot.hasItem()) continue;

      ItemStack stack = slot.getItem();
      if (!matchesStack(stack, isBook, expectedEnchants, selectedItemId)) continue;

      int repairCost = Math.max(0, stack.getOrDefault(DataComponents.REPAIR_COST, 0));
      if (bestSlot == null || repairCost < bestRepairCost) {
        bestSlot = slot;
        bestRepairCost = repairCost;
        if (repairCost == 0) {
          return bestSlot;
        }
      }
    }
    return bestSlot;
  }

  private static boolean matchesStack(
      ItemStack stack,
      boolean isBook,
      Set<EnchantmentEntry> expectedEnchants,
      String selectedItemId) {
    if (stack.isEmpty()) return false;
    if (isBook) {
      if (!stack.is(Items.ENCHANTED_BOOK)) return false;
    } else {
      String itemId = InventoryScanner.resolveEnchantableItemId(stack);
      if (itemId == null || !itemId.equals(selectedItemId)) return false;
    }
    ItemEnchantments enchants = EnchantmentHelper.getEnchantmentsForCrafting(stack);
    // Avoid allocating a LinkedHashSet per frame when the enchantment count cannot match.
    if (enchants.size() != expectedEnchants.size()) {
      return false;
    }
    if (expectedEnchants.isEmpty()) {
      return true;
    }
    return extractEnchantEntries(enchants).equals(expectedEnchants);
  }

  public static Set<EnchantmentEntry> extractEnchantEntries(ItemStack stack) {
    return extractEnchantEntries(EnchantmentHelper.getEnchantmentsForCrafting(stack));
  }

  private static Set<EnchantmentEntry> extractEnchantEntries(ItemEnchantments enchants) {
    Set<EnchantmentEntry> entries = new LinkedHashSet<>(enchants.size());
    for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchants.entrySet()) {
      entry
          .getKey()
          .unwrapKey()
          .ifPresent(key ->
              entries.add(new EnchantmentEntry(key.identifier().getPath(), entry.getIntValue())));
    }
    return entries;
  }

  private static void drawSlotHighlight(
      GuiGraphicsExtractor g, int x, int y, int fillColor, int borderColor) {
    g.fill(x, y, x + 16, y + 16, fillColor);
    g.fill(x - 1, y - 1, x + 17, y, borderColor);
    g.fill(x - 1, y + 16, x + 17, y + 17, borderColor);
    g.fill(x - 1, y, x, y + 16, borderColor);
    g.fill(x + 16, y, x + 17, y + 16, borderColor);
  }

  private static MergeStep findNextPendingStep(PlannerState state, OptimizationResult plan) {
    for (MergeStep step : plan.steps()) {
      if (!state.completedSteps.contains(step.stepNumber())) {
        return step;
      }
    }
    return null;
  }

  private static ItemStack resolveIcon(String itemId) {
    if (!Objects.equals(cachedItemId, itemId)) {
      cachedItemId = itemId;
      cachedItemIcon =
          EnchantmentData.getItem(itemId)
              .map(def -> Identifier.tryParse(def.minecraftItemId()))
              .flatMap(BuiltInRegistries.ITEM::getOptional)
              .map(ItemStack::new)
              .orElseGet(() -> new ItemStack(Items.DIAMOND_SWORD));
    }
    return cachedItemIcon;
  }
}
