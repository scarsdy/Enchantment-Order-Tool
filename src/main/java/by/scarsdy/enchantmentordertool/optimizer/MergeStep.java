package by.scarsdy.enchantmentordertool.optimizer;

public record MergeStep(
    int stepNumber,
    String leftLabel,
    String rightLabel,
    String resultLabel,
    boolean leftIsBook,
    boolean rightIsBook,
    int levelCost,
    int xpCost,
    int resultingWorkPenalty) {}
