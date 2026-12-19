package by.scarsdy.enchantmentordertool.client.scanner;

import by.scarsdy.enchantmentordertool.client.gui.AnvilOverlayRenderer;
import by.scarsdy.enchantmentordertool.client.state.PlannerState;
import by.scarsdy.enchantmentordertool.optimizer.EnchantmentEntry;
import by.scarsdy.enchantmentordertool.optimizer.MergeStep;
import by.scarsdy.enchantmentordertool.optimizer.OptimizationResult;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class AnvilProgressTracker {

  private static final int CONSUME_GRACE_TICKS = 5;

  private static ItemStack pendingLeft = ItemStack.EMPTY;
  private static ItemStack pendingRight = ItemStack.EMPTY;
  private static ItemStack pendingResult = ItemStack.EMPTY;
  private static int pendingRightCount = 0;
  private static int awaitingConsumeTicks = 0;

  private AnvilProgressTracker() {}

  public static void tick(Minecraft client) {
    if (!(client.gui.screen() instanceof AnvilScreen anvilScreen) || client.player == null) {
      reset();
      return;
    }

    AnvilMenu menu = anvilScreen.getMenu();
    ItemStack left = menu.getSlot(0).getItem();
    ItemStack right = menu.getSlot(1).getItem();
    ItemStack result = menu.getSlot(2).getItem();

    if (!result.isEmpty() && !left.isEmpty() && !right.isEmpty()) {
      pendingLeft = left.copy();
      pendingRight = right.copy();
      pendingResult = result.copy();
      pendingRightCount = right.getCount();
      awaitingConsumeTicks = CONSUME_GRACE_TICKS;
      return;
    }

    if (!pendingResult.isEmpty() && result.isEmpty()) {
      boolean leftConsumed = left.isEmpty();
      boolean rightConsumed = right.isEmpty() || right.getCount() < pendingRightCount;
      if (leftConsumed && rightConsumed) {
        markMatchingStepCompleted(client, pendingLeft, pendingRight);
        reset();
        return;
      }

      if (--awaitingConsumeTicks <= 0) {
        reset();
      }
      return;
    }

    if (result.isEmpty()) {
      reset();
    }
  }

  private static void markMatchingStepCompleted(Minecraft client, ItemStack left, ItemStack right) {
    PlannerState state = PlannerState.get();
    OptimizationResult plan = state.lastResult;
    if (plan == null || !plan.success() || plan.steps().isEmpty()) {
      return;
    }

    boolean leftIsBook = left.is(Items.ENCHANTED_BOOK);
    boolean rightIsBook = right.is(Items.ENCHANTED_BOOK);
    String leftItemId = leftIsBook ? null : InventoryScanner.resolveEnchantableItemId(left);
    String rightItemId = rightIsBook ? null : InventoryScanner.resolveEnchantableItemId(right);
    Set<EnchantmentEntry> leftEnchants = AnvilOverlayRenderer.extractEnchantEntries(left);
    Set<EnchantmentEntry> rightEnchants = AnvilOverlayRenderer.extractEnchantEntries(right);

    MergeStep matched = null;
    for (MergeStep step : plan.steps()) {
      if (state.completedSteps.contains(step.stepNumber())) continue;
      if (step.leftIsBook() != leftIsBook || step.rightIsBook() != rightIsBook) continue;

      if (matchesSide(
              step.leftEnchants(), leftIsBook, leftEnchants, leftItemId, state.selectedItemId)
          && matchesSide(
              step.rightEnchants(),
              rightIsBook,
              rightEnchants,
              rightItemId,
              state.selectedItemId)) {
        matched = step;
        break;
      }
    }

    if (matched == null) return;

    state.completedSteps.add(matched.stepNumber());
    if (state.completedSteps.size() >= plan.steps().size()) {
      state.clearSelection();
      client
          .getSoundManager()
          .play(SimpleSoundInstance.forUI(Holder.direct(SoundEvents.PLAYER_LEVELUP)));
    } else {
      client
          .getSoundManager()
          .play(SimpleSoundInstance.forUI(Holder.direct(SoundEvents.EXPERIENCE_ORB_PICKUP)));
    }
  }

  private static boolean matchesSide(
      Set<EnchantmentEntry> expected,
      boolean isBook,
      Set<EnchantmentEntry> actual,
      String itemId,
      String selectedItemId) {
    if (isBook) {
      return actual.equals(expected);
    }
    if (itemId == null || !itemId.equals(selectedItemId)) {
      return false;
    }
    // Keep unenchanted manual-plan steps permissive on the base item side while requiring exact
    // enchantments once the step expects them.
    return expected.isEmpty() || actual.equals(expected);
  }

  private static void reset() {
    pendingLeft = ItemStack.EMPTY;
    pendingRight = ItemStack.EMPTY;
    pendingResult = ItemStack.EMPTY;
    pendingRightCount = 0;
    awaitingConsumeTicks = 0;
  }
}
