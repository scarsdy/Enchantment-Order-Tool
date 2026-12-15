package by.scarsdy.enchantmentordertool.client.state;

import by.scarsdy.enchantmentordertool.optimizer.EnchantmentEntry;
import by.scarsdy.enchantmentordertool.optimizer.OptimizationResult;
import by.scarsdy.enchantmentordertool.optimizer.OptimizeMode;
import java.util.*;

/**
 * Keeps the user's planner selection and the latest calculated plan in memory. The revision token
 * prevents asynchronous calculations from overwriting a result after the user has changed the
 * inputs.
 */
public final class PlannerState {
  private static final PlannerState INSTANCE = new PlannerState();

  public record CalculationToken(long sequence, long revision) {}

  public String selectedItemId = "sword";
  private final Map<String, Integer> selectedEnchantLevels = new LinkedHashMap<>();
  private final Map<String, Integer> selectedEnchantLevelsView =
      Collections.unmodifiableMap(selectedEnchantLevels);
  public OptimizeMode mode = OptimizeMode.LEAST_XP;
  public boolean allowIncompatible = false;
  public boolean allowMany = false;
  public String itemSearchQuery = "";

  public OptimizationResult lastResult = null;
  public final Set<Integer> completedSteps = new HashSet<>();
  public boolean isCalculating = false;

  private long revision;
  private long calculationSequence;

  public static PlannerState get() {
    return INSTANCE;
  }

  public Map<String, Integer> selectedEnchantLevels() {
    return selectedEnchantLevelsView;
  }

  public void selectItem(String itemId) {
    if (!Objects.equals(this.selectedItemId, itemId)) {
      this.selectedItemId = itemId;
      this.selectedEnchantLevels.clear();
      markDirty();
    }
  }

  public void setEnchantLevel(String enchantmentId, int level) {
    Integer previous = selectedEnchantLevels.put(enchantmentId, level);
    if (!Objects.equals(previous, level)) {
      markDirty();
    }
  }

  public void removeEnchantment(String enchantmentId) {
    if (selectedEnchantLevels.remove(enchantmentId) != null) {
      markDirty();
    }
  }

  public void setMode(OptimizeMode mode) {
    OptimizeMode nextMode = Objects.requireNonNull(mode, "mode");
    if (this.mode != nextMode) {
      this.mode = nextMode;
      markDirty();
    }
  }

  public void clearSelection() {
    if (!selectedEnchantLevels.isEmpty()
        || lastResult != null
        || !completedSteps.isEmpty()
        || isCalculating) {
      selectedEnchantLevels.clear();
      markDirty();
    }
  }

  /** Invalidates displayed and in-flight work after an input change. */
  public void markDirty() {
    revision++;
    lastResult = null;
    completedSteps.clear();
    isCalculating = false;
  }

  public List<EnchantmentEntry> toEntries() {
    List<EnchantmentEntry> entries = new ArrayList<>(selectedEnchantLevels.size());
    for (var entry : selectedEnchantLevels.entrySet()) {
      entries.add(new EnchantmentEntry(entry.getKey(), entry.getValue()));
    }
    return List.copyOf(entries);
  }

  public CalculationToken beginCalculation() {
    isCalculating = true;
    return new CalculationToken(++calculationSequence, revision);
  }

  /**
   * Applies a result only if it still belongs to the current inputs and the most recently started
   * request.
   */
  public boolean completeCalculation(CalculationToken token, OptimizationResult result) {
    if (token == null || token.sequence() != calculationSequence || token.revision() != revision) {
      return false;
    }
    lastResult = Objects.requireNonNull(result, "result");
    completedSteps.clear();
    isCalculating = false;
    return true;
  }

  /** Applies a synchronous validation result and invalidates pending work. */
  public void setResult(OptimizationResult result) {
    calculationSequence++;
    lastResult = Objects.requireNonNull(result, "result");
    completedSteps.clear();
    isCalculating = false;
  }

  private PlannerState() {}
}
