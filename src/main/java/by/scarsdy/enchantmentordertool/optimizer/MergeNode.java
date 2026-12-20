package by.scarsdy.enchantmentordertool.optimizer;

import by.scarsdy.enchantmentordertool.data.EnchantmentData;
import by.scarsdy.enchantmentordertool.data.EnchantmentData.EnchantDef;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
  public final Set<EnchantmentEntry> enchantments;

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
      String leafLabel,
      Set<EnchantmentEntry> enchantments) {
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
    this.enchantments = Set.copyOf(enchantments);
  }

  public static MergeNode baseItem(String namespace, long mask, int value, String label) {
    return baseItem(namespace, mask, value, label, Set.of(), 0);
  }

  public static MergeNode baseItem(
      String namespace, long mask, int value, String label, Set<EnchantmentEntry> enchantments) {
    return baseItem(namespace, mask, value, label, enchantments, 0);
  }

  public static MergeNode baseItem(
      String namespace,
      long mask,
      int value,
      String label,
      Set<EnchantmentEntry> enchantments,
      int initialWork) {
    return new MergeNode(
        namespace, mask, value, Math.max(0, initialWork), 0, 0, 0, null, null, label, enchantments);
  }

  public static MergeNode bookLeaf(long mask, int value, String label) {
    return bookLeaf(mask, value, label, Set.of(), 0);
  }

  public static MergeNode bookLeaf(long mask, int value, String label, EnchantmentEntry entry) {
    return bookLeaf(mask, value, label, Set.of(entry), 0);
  }

  public static MergeNode bookLeaf(
      long mask, int value, String label, Set<EnchantmentEntry> enchantments) {
    return bookLeaf(mask, value, label, enchantments, 0);
  }

  public static MergeNode bookLeaf(
      long mask, int value, String label, Set<EnchantmentEntry> enchantments, int initialWork) {
    return new MergeNode(
        "book", mask, value, Math.max(0, initialWork), 0, 0, 0, null, null, label, enchantments);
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

    boolean hasOverlap = (left.enchantMask & right.enchantMask) != 0;
    long sacrificeCost;
    Set<EnchantmentEntry> mergedEnchants;
    long combinedValue;

    if (!hasOverlap) {
      sacrificeCost = right.value;
      mergedEnchants = mergeEnchantments(left.enchantments, right.enchantments);
      combinedValue = (long) left.value + right.value;
    } else {
      Map<String, Integer> leftMap = toLevelMap(left.enchantments);
      Map<String, Integer> resultMap = new LinkedHashMap<>(leftMap);
      sacrificeCost = 0L;

      for (EnchantmentEntry entry : right.enchantments) {
        EnchantDef def = EnchantmentData.getEnchant(entry.id()).orElse(null);
        if (def == null) continue;

        int rightLevel = Math.max(1, Math.min(entry.level(), def.levelMax()));
        Integer leftLevel = leftMap.get(entry.id());
        int finalLevel;
        if (leftLevel == null) {
          finalLevel = rightLevel;
        } else if (leftLevel == rightLevel) {
          finalLevel = Math.min(leftLevel + 1, def.levelMax());
        } else {
          finalLevel = Math.max(leftLevel, rightLevel);
        }
        sacrificeCost += (long) finalLevel * def.weight();
        resultMap.put(entry.id(), finalLevel);
      }

      Set<EnchantmentEntry> out = new LinkedHashSet<>(resultMap.size());
      combinedValue = 0L;
      for (var entry : resultMap.entrySet()) {
        EnchantDef def = EnchantmentData.getEnchant(entry.getKey()).orElse(null);
        if (def != null) {
          combinedValue += (long) entry.getValue() * def.weight();
        }
        out.add(new EnchantmentEntry(entry.getKey(), entry.getValue()));
      }
      mergedEnchants = out;
    }

    long mergeCost = sacrificeCost + leftPenalty + rightPenalty;
    if (mergeCost > maxMergeLevels || mergeCost > Integer.MAX_VALUE) {
      return null;
    }

    int cost = (int) mergeCost;
    int newWork = Math.max(left.work, right.work) + 1;
    int stepXp = EnchantmentOptimizer.experience(cost);
    long cumulativeXp = (long) left.totalXp + right.totalXp + stepXp;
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
        null,
        mergedEnchants);
  }

  private static Map<String, Integer> toLevelMap(Set<EnchantmentEntry> entries) {
    Map<String, Integer> map = new LinkedHashMap<>(entries.size());
    for (EnchantmentEntry entry : entries) {
      map.merge(entry.id(), entry.level(), Math::max);
    }
    return map;
  }

  private static Set<EnchantmentEntry> mergeEnchantments(
      Set<EnchantmentEntry> left, Set<EnchantmentEntry> right) {
    Set<EnchantmentEntry> out = new LinkedHashSet<>(left.size() + right.size());
    out.addAll(left);
    out.addAll(right);
    return out;
  }

  public boolean isLeaf() {
    return left == null && right == null;
  }

  public int priorWorkPenalty() {
    return (int) Math.min(workPenalty(work), Integer.MAX_VALUE);
  }

  private static long workPenalty(int work) {
    if (work < 0 || work >= 63) {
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

    List<String> enchantLabels = new ArrayList<>(enchantments.size());
    for (EnchantmentEntry entry : enchantments) {
      EnchantDef def = EnchantmentData.getEnchant(entry.id()).orElse(null);
      if (def == null) continue;
      enchantLabels.add(def.localizedName() + " " + EnchantmentData.toRoman(entry.level()));
    }

    if ("book".equals(namespace) || "book_base".equals(namespace)) {
      return String.join(" + ", enchantLabels);
    }

    String baseName =
        EnchantmentData.getItem(namespace)
            .map(EnchantmentData.ItemDef::localizedName)
            .orElseGet(() -> findBaseLeafLabel());
    // Strip any "(...)" suffix from the original scanned label before adding the merged list.
    int parenIdx = baseName.indexOf(" (");
    if (parenIdx > 0) {
      baseName = baseName.substring(0, parenIdx);
    }
    return enchantLabels.isEmpty()
        ? baseName
        : baseName + " (" + String.join(", ", enchantLabels) + ")";
  }

  private String findBaseLeafLabel() {
    if (isLeaf()) return leafLabel != null ? leafLabel : namespace;
    if (left != null && !"book".equals(left.namespace)) {
      return left.findBaseLeafLabel();
    }
    if (right != null && !"book".equals(right.namespace)) {
      return right.findBaseLeafLabel();
    }
    return namespace;
  }
}
