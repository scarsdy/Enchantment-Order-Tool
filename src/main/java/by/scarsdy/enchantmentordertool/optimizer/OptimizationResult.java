package by.scarsdy.enchantmentordertool.optimizer;

import java.util.List;
import net.minecraft.network.chat.Component;

public record OptimizationResult(
    boolean success,
    Component errorMessage,
    List<MergeStep> steps,
    int totalLevels,
    int totalXpSequential,
    int totalXpAllAtOnce,
    int finalWorkPenalty) {
  public OptimizationResult {
    steps = steps == null ? List.of() : List.copyOf(steps);
  }

  public static OptimizationResult failure(String translationKey, Object... arguments) {
    return new OptimizationResult(
        false, Component.translatable(translationKey, arguments), List.of(), 0, 0, 0, 0);
  }
}
