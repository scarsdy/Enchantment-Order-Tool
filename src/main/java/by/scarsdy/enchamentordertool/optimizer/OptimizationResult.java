package by.scarsdy.enchamentordertool.optimizer;

import java.util.List;

public record OptimizationResult(
	boolean success,
	String errorMessage,
	List<MergeStep> steps,
	int totalLevels,
	int totalXpSequential,
	int totalXpAllAtOnce,
	int finalWorkPenalty
) {
	public static OptimizationResult failure(String message) {
		return new OptimizationResult(false, message, List.of(), 0, 0, 0, 0);
	}
}
