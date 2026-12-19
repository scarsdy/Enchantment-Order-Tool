package by.scarsdy.enchantmentordertool.client.state;

import by.scarsdy.enchantmentordertool.client.scanner.InventoryScanner;
import by.scarsdy.enchantmentordertool.client.scanner.InventoryScanner.ScanSnapshot;
import by.scarsdy.enchantmentordertool.data.EnchantmentData;
import by.scarsdy.enchantmentordertool.optimizer.EnchantmentEntry;
import by.scarsdy.enchantmentordertool.optimizer.EnchantmentOptimizer;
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
  public Map<String, Integer> bookInitialWorks = Map.of();
  public OptimizeMode mode = OptimizeMode.LEAST_XP;
  public boolean allowIncompatible = false;
  public boolean allowMany = false;
  public String itemSearchQuery = "";

  public OptimizationResult lastResult = null;
  public final Set<Integer> completedSteps = new HashSet<>();
  public boolean isCalculating = false;

  public int playerExperienceLevel = 0;
  public int lastScannedBooks = 0;

  public int baseItemWork = 0;
  public int baseItemRepairCost = 0;
  public List<EnchantmentEntry> baseItemEnchants = List.of();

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
      this.lastScannedBooks = 0;
      this.baseItemWork = 0;
      this.baseItemRepairCost = 0;
      this.baseItemEnchants = List.of();
      this.bookInitialWorks = Map.of();
      markDirty();
    }
  }

  public void setEnchantLevel(String enchantmentId, int level) {
    Integer previous = selectedEnchantLevels.put(enchantmentId, level);
    if (!Objects.equals(previous, level)) {
      clearBookWork(enchantmentId);
      markDirty();
    }
  }

  public void removeEnchantment(String enchantmentId) {
    if (selectedEnchantLevels.remove(enchantmentId) != null) {
      clearBookWork(enchantmentId);
      markDirty();
    }
  }

  private void clearBookWork(String enchantmentId) {
    if (bookInitialWorks.containsKey(enchantmentId)) {
      Map<String, Integer> copy = new LinkedHashMap<>(bookInitialWorks);
      copy.remove(enchantmentId);
      bookInitialWorks = Map.copyOf(copy);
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
    boolean hadScanState =
        lastScannedBooks != 0
            || baseItemWork != 0
            || baseItemRepairCost != 0
            || !baseItemEnchants.isEmpty()
            || !bookInitialWorks.isEmpty();
    if (!selectedEnchantLevels.isEmpty()
        || lastResult != null
        || !completedSteps.isEmpty()
        || isCalculating
        || hadScanState) {
      selectedEnchantLevels.clear();
      lastScannedBooks = 0;
      baseItemWork = 0;
      baseItemRepairCost = 0;
      baseItemEnchants = List.of();
      bookInitialWorks = Map.of();
      markDirty();
    }
  }

  public int applyScan(ScanSnapshot snapshot) {
    this.playerExperienceLevel = snapshot.playerExperienceLevel();
    this.lastScannedBooks = snapshot.scannedBookCount();

    if (snapshot.detectedItemId() != null) {
      this.selectedItemId = snapshot.detectedItemId();
    }

    if ("book".equals(selectedItemId)) {
      this.baseItemRepairCost = 0;
      this.baseItemWork = 0;
      this.baseItemEnchants = List.of();
    } else {
      this.baseItemRepairCost = Math.max(0, snapshot.itemRepairCost());
      this.baseItemWork = InventoryScanner.repairCostToWork(this.baseItemRepairCost);
      List<EnchantmentEntry> existing = new ArrayList<>();
      for (var entry : snapshot.itemEnchants().entrySet()) {
        existing.add(new EnchantmentEntry(entry.getKey(), entry.getValue()));
      }
      this.baseItemEnchants = List.copyOf(existing);
    }

    selectedEnchantLevels.clear();
    Set<String> allowedIds = new HashSet<>();
    for (var def : EnchantmentData.getCompatibleEnchants(selectedItemId, allowIncompatible)) {
      allowedIds.add(def.id());
    }

    int maxAllowed = EnchantmentOptimizer.MAXIMUM_EXACT_ENCHANTMENTS;
    for (Map.Entry<String, Integer> entry : snapshot.bookEnchants().entrySet()) {
      if (selectedEnchantLevels.size() >= maxAllowed) break;

      String enchantId = entry.getKey();
      int level = entry.getValue();
      if (!allowedIds.contains(enchantId)) continue;

      int existingLevel = snapshot.itemEnchants().getOrDefault(enchantId, 0);
      var def = EnchantmentData.getEnchant(enchantId).orElse(null);
      boolean canUpgrade = def != null && existingLevel == level && level < def.levelMax();
      if (existingLevel >= level && !canUpgrade) continue;

      if (!allowIncompatible && hasConflictWithCurrentItem(enchantId)) continue;
      selectedEnchantLevels.put(enchantId, level);
    }

    Map<String, Integer> works = new LinkedHashMap<>();
    for (var entry : snapshot.bookRepairCosts().entrySet()) {
      if (selectedEnchantLevels.containsKey(entry.getKey()) && entry.getValue() > 0) {
        works.put(entry.getKey(), InventoryScanner.repairCostToWork(entry.getValue()));
      }
    }
    this.bookInitialWorks = Map.copyOf(works);

    if (selectedEnchantLevels.size() > 10) {
      this.allowMany = true;
    }

    markDirty();
    return selectedEnchantLevels.size();
  }

  public boolean hasConflictWithCurrentItem(String candidateId) {
    return conflictsWith(candidateId, selectedEnchantLevels.keySet());
  }

  /**
   * Removes selections that are incompatible with the item type, existing base enchantments, or
   * earlier entries when allowIncompatible is turned off.
   */
  public int pruneIncompatibleSelections() {
    if (selectedEnchantLevels.isEmpty()) {
      return 0;
    }

    Set<String> allowedIds = new HashSet<>();
    for (var def : EnchantmentData.getCompatibleEnchants(selectedItemId, false)) {
      allowedIds.add(def.id());
    }

    Map<String, Integer> kept = new LinkedHashMap<>();
    int removed = 0;
    for (var entry : selectedEnchantLevels.entrySet()) {
      String candidateId = entry.getKey();
      if (!allowedIds.contains(candidateId) || conflictsWith(candidateId, kept.keySet())) {
        removed++;
        continue;
      }
      kept.put(candidateId, entry.getValue());
    }

    if (removed == 0) {
      return 0;
    }

    selectedEnchantLevels.clear();
    selectedEnchantLevels.putAll(kept);
    if (!bookInitialWorks.isEmpty()) {
      Map<String, Integer> keptWorks = new LinkedHashMap<>();
      for (var entry : bookInitialWorks.entrySet()) {
        if (kept.containsKey(entry.getKey())) {
          keptWorks.put(entry.getKey(), entry.getValue());
        }
      }
      bookInitialWorks = Map.copyOf(keptWorks);
    }

    markDirty();
    return removed;
  }

  private boolean conflictsWith(String candidateId, Set<String> chosenIds) {
    for (String chosenId : chosenIds) {
      if (EnchantmentData.areIncompatible(chosenId, candidateId)) {
        return true;
      }
    }
    for (EnchantmentEntry existing : baseItemEnchants) {
      if (EnchantmentData.areIncompatible(existing.id(), candidateId)) {
        return true;
      }
    }
    return false;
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
