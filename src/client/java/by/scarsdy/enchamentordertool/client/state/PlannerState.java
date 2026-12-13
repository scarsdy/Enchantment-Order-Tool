package by.scarsdy.enchamentordertool.client.state;

import by.scarsdy.enchamentordertool.optimizer.EnchantmentEntry;
import by.scarsdy.enchamentordertool.optimizer.OptimizationResult;
import by.scarsdy.enchamentordertool.optimizer.OptimizeMode;

import java.util.*;

/**
 * Keeps the user's selected item, enchantments, options, last calculated plan,
 * and checked-off steps in memory while playing.
 */
public final class PlannerState {
	private static final PlannerState INSTANCE = new PlannerState();

	public String selectedItemId = "sword";
	public final Map<String, Integer> selectedEnchantLevels = new LinkedHashMap<>();
	public OptimizeMode mode = OptimizeMode.LEAST_XP;
	public boolean allowIncompatible = false;
	public boolean allowMany = false;
	public String itemSearchQuery = "";

	public OptimizationResult lastResult = null;
	public final Set<Integer> completedSteps = new HashSet<>();
	public boolean isCalculating = false;

	public static PlannerState get() {
		return INSTANCE;
	}

	public void selectItem(String itemId) {
		if (!Objects.equals(this.selectedItemId, itemId)) {
			this.selectedItemId = itemId;
			this.selectedEnchantLevels.clear();
			this.lastResult = null;
			this.completedSteps.clear();
		}
	}

	public void clearSelection() {
		this.selectedEnchantLevels.clear();
		this.lastResult = null;
		this.completedSteps.clear();
	}

	public List<EnchantmentEntry> toEntries() {
		List<EnchantmentEntry> list = new ArrayList<>(selectedEnchantLevels.size());
		for (var e : selectedEnchantLevels.entrySet()) {
			list.add(new EnchantmentEntry(e.getKey(), e.getValue()));
		}
		return list;
	}

	public void setResult(OptimizationResult result) {
		this.lastResult = result;
		this.completedSteps.clear();
		this.isCalculating = false;
	}

	private PlannerState() {}
}
