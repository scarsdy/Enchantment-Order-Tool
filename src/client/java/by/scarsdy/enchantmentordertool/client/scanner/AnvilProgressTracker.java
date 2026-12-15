package by.scarsdy.enchantmentordertool.client.scanner;

import by.scarsdy.enchantmentordertool.client.state.PlannerState;
import by.scarsdy.enchantmentordertool.data.EnchantmentData;
import by.scarsdy.enchantmentordertool.optimizer.MergeStep;
import by.scarsdy.enchantmentordertool.optimizer.OptimizationResult;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;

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
    Set<String> leftNames = extractLocalizedNames(left);
    Set<String> rightNames = extractLocalizedNames(right);

    MergeStep matched = null;
    for (MergeStep step : plan.steps()) {
      if (state.completedSteps.contains(step.stepNumber())) continue;
      if (step.leftIsBook() != leftIsBook || step.rightIsBook() != rightIsBook) continue;

      if (matchesSide(step.leftLabel(), leftIsBook, leftNames)
          && matchesSide(step.rightLabel(), rightIsBook, rightNames)) {
        matched = step;
        break;
      }
    }

    // // Fallback: if the localized names do not match exactly, use the first pending step of the
    // same type.
    if (matched == null) {
      for (MergeStep step : plan.steps()) {
        if (state.completedSteps.contains(step.stepNumber())) continue;
        if (step.leftIsBook() == leftIsBook && step.rightIsBook() == rightIsBook) {
          matched = step;
          break;
        }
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

  private static boolean matchesSide(String label, boolean isBook, Set<String> enchantNames) {
    if (!isBook || enchantNames.isEmpty()) {
      return true;
    }
    String lowerLabel = label.toLowerCase(Locale.ROOT);
    for (String name : enchantNames) {
      if (lowerLabel.contains(name.toLowerCase(Locale.ROOT))) {
        return true;
      }
    }
    return false;
  }

  private static Set<String> extractLocalizedNames(ItemStack stack) {
    Set<String> names = new LinkedHashSet<>();
    ItemEnchantments enchants = EnchantmentHelper.getEnchantmentsForCrafting(stack);
    for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchants.entrySet()) {
      entry
          .getKey()
          .unwrapKey()
          .flatMap(key -> EnchantmentData.getEnchant(key.identifier().getPath()))
          .ifPresent(def -> names.add(def.localizedName()));
    }
    return names;
  }

  private static void reset() {
    pendingLeft = ItemStack.EMPTY;
    pendingRight = ItemStack.EMPTY;
    pendingResult = ItemStack.EMPTY;
    pendingRightCount = 0;
    awaitingConsumeTicks = 0;
  }
}
