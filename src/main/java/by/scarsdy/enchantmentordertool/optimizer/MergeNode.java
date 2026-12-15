package by.scarsdy.enchantmentordertool.optimizer;

import java.util.List;

/** Immutable node representing either a base item, a single enchanted book, or an anvil merge. */
public final class MergeNode {
  public final String namespace; // "item", "book", or base enchant id (for book mode)
  public final long enchantMask; // 64-bit bitmask of enchantments contained
  public final int value; // sum of level * weight
  public final int work; // prior work count (penalty = 2^work - 1)
  public final int totalXp; // cumulative XP spent in all merges inside this subtree
  public final int stepCost; // anvil level cost of THIS merge (0 for leaves)
  public final int stepXp; // XP equivalent of THIS merge (0 for leaves)
  public final MergeNode left;
  public final MergeNode right;
  public final String leafLabel; // display label if leaf

  private MergeNode(
      String namespace,
      long enchantMask,
      int value,
      int work,
      int totalXp,
      int stepCost,
      int stepXp,
      MergeNode left,
      MergeNode right,
      String leafLabel) {
    this.namespace = namespace;
    this.enchantMask = enchantMask;
    this.value = value;
    this.work = work;
    this.totalXp = totalXp;
    this.stepCost = stepCost;
    this.stepXp = stepXp;
    this.left = left;
    this.right = right;
    this.leafLabel = leafLabel;
  }

  public static MergeNode baseItem(String namespace, long mask, int value, String label) {
    return new MergeNode(namespace, mask, value, 0, 0, 0, 0, null, null, label);
  }

  public static MergeNode bookLeaf(long mask, int value, String label) {
    return new MergeNode("book", mask, value, 0, 0, 0, 0, null, null, label);
  }

  public static MergeNode merge(MergeNode left, MergeNode right, int maxMergeLevels) {
    if (left == null || right == null || maxMergeLevels < 0) {
      return null;
    }

    long leftPenalty = workPenalty(left.work);
    long rightPenalty = workPenalty(right.work);
    if (leftPenalty > maxMergeLevels || rightPenalty > maxMergeLevels) {
      return null;
    }
    long mergeCost = (long) right.value + leftPenalty + rightPenalty;
    if (mergeCost > maxMergeLevels || mergeCost > Integer.MAX_VALUE) {
      return null;
    }

    int cost = (int) mergeCost;
    int newWork = Math.max(left.work, right.work) + 1;
    int stepXp = EnchantmentOptimizer.experience(cost);
    long cumulativeXp = (long) left.totalXp + right.totalXp + stepXp;
    long combinedValue = (long) left.value + right.value;
    if (cumulativeXp > Integer.MAX_VALUE || combinedValue > Integer.MAX_VALUE) {
      return null;
    }
    int newXp = (int) cumulativeXp;
    long newMask = left.enchantMask | right.enchantMask;
    String newNamespace =
        "book".equals(left.namespace) && !"book".equals(right.namespace)
            ? right.namespace
            : left.namespace;
    return new MergeNode(
        newNamespace,
        newMask,
        (int) combinedValue,
        newWork,
        newXp,
        cost,
        stepXp,
        left,
        right,
        null);
  }

  public boolean isLeaf() {
    return left == null && right == null;
  }

  public int priorWorkPenalty() {
    return (int) Math.min(workPenalty(work), Integer.MAX_VALUE);
  }

  private static long workPenalty(int work) {
    if (work < 0) {
      return Long.MAX_VALUE;
    }
    if (work >= 63) {
      return Long.MAX_VALUE;
    }
    return (1L << work) - 1L;
  }

  public void collectLabels(List<String> out) {
    if (isLeaf()) {
      if (leafLabel != null) out.add(leafLabel);
      return;
    }
    if (left != null) left.collectLabels(out);
    if (right != null) right.collectLabels(out);
  }

  public String describeCompact() {
    if (isLeaf()) return leafLabel != null ? leafLabel : namespace;
    java.util.ArrayList<String> parts = new java.util.ArrayList<>();
    collectLabels(parts);
    return String.join(" + ", parts);
  }
}
