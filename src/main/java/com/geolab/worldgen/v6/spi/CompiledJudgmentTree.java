package com.geolab.worldgen.v6.spi;

import com.geolab.worldgen.v6.core.V6DeterministicHash;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * High-speed O(depth) declarative scientific judgment tree with explicit edge-case override priority
 * and optional C2 quintic Hermite soft boundary transition weights.
 *
 * <p>Replaces multi-step PDE evolution loops for qualitative landform and situation routing while
 * preserving continuous diversity when paired with single-pass parametric synthesis.</p>
 */
public final class CompiledJudgmentTree<C, R> {

    public record Evaluation<R>(
            String ruleId,
            R primary,
            String secondaryRuleId,
            R secondary,
            double blendToSecondary
    ) {
        public boolean isBlended() {
            return secondary != null && blendToSecondary > 1e-6;
        }
    }

    public sealed interface Node<C, R> permits BranchNode, PriorityGroupNode, LeafNode {}

    public record LeafNode<C, R>(String ruleId, R payload) implements Node<C, R> {
        public LeafNode {
            Objects.requireNonNull(ruleId, "ruleId");
            Objects.requireNonNull(payload, "payload");
            if (ruleId.isBlank()) throw new IllegalArgumentException("Blank judgment ruleId");
        }
    }

    /**
     * Binary scientific threshold or predicate split.
     * When {@code signedMarginOrNull} is provided and {@code halfBand > 0}, values within
     * {@code [-halfBand, +halfBand]} around 0 produce a C2 smooth transition weight between the
     * false-branch leaf and true-branch leaf.
     */
    public record BranchNode<C, R>(
            String branchId,
            Predicate<C> condition,
            ToDoubleFunction<C> signedMarginOrNull,
            double halfBand,
            Node<C, R> whenTrue,
            Node<C, R> whenFalse
    ) implements Node<C, R> {
        public BranchNode {
            Objects.requireNonNull(branchId, "branchId");
            Objects.requireNonNull(condition, "condition");
            Objects.requireNonNull(whenTrue, "whenTrue");
            Objects.requireNonNull(whenFalse, "whenFalse");
        }
    }

    public record GuardedRule<C, R>(
            String guardId,
            int specificityPriority,
            Predicate<C> guard,
            Node<C, R> target
    ) {
        public GuardedRule {
            Objects.requireNonNull(guardId, "guardId");
            Objects.requireNonNull(guard, "guard");
            Objects.requireNonNull(target, "target");
        }
    }

    /**
     * Ordered priority rule table allowing rare geological edge cases (higher specificityPriority)
     * to override general domain rules cleanly and exhaustively fall back to a guaranteed default.
     */
    public record PriorityGroupNode<C, R>(
            String groupId,
            List<GuardedRule<C, R>> orderedRules,
            Node<C, R> fallback
    ) implements Node<C, R> {
        public PriorityGroupNode {
            Objects.requireNonNull(groupId, "groupId");
            Objects.requireNonNull(orderedRules, "orderedRules");
            Objects.requireNonNull(fallback, "fallback");
            List<GuardedRule<C, R>> sorted = new ArrayList<>(orderedRules);
            sorted.sort(Comparator.comparingInt((GuardedRule<C, R> r) -> r.specificityPriority()).reversed());
            orderedRules = Collections.unmodifiableList(sorted);
        }
    }

    private final String treeId;
    private final Node<C, R> root;
    private final Set<String> leafRuleIds;
    private final int nodeCount;

    public CompiledJudgmentTree(String treeId, Node<C, R> root) {
        this.treeId = Objects.requireNonNull(treeId, "treeId");
        this.root = Objects.requireNonNull(root, "root");
        LinkedHashSet<String> leaves = new LinkedHashSet<>();
        this.nodeCount = inspect(root, leaves);
        if (leaves.isEmpty()) throw new IllegalArgumentException("Judgment tree has no leaves: " + treeId);
        this.leafRuleIds = Collections.unmodifiableSet(leaves);
    }

    public String treeId() { return treeId; }
    public Set<String> leafRuleIds() { return leafRuleIds; }
    public int nodeCount() { return nodeCount; }

    /** Fast deterministic crisp evaluation in O(depth). */
    public LeafNode<C, R> evaluateCrisp(C context) {
        Node<C, R> cur = root;
        while (true) {
            if (cur instanceof LeafNode<C, R> leaf) {
                return leaf;
            } else if (cur instanceof BranchNode<C, R> branch) {
                boolean pass = branch.signedMarginOrNull() != null
                        ? branch.signedMarginOrNull().applyAsDouble(context) >= 0.0
                        : branch.condition().test(context);
                cur = pass ? branch.whenTrue() : branch.whenFalse();
            } else if (cur instanceof PriorityGroupNode<C, R> group) {
                Node<C, R> matched = null;
                for (int i = 0, n = group.orderedRules().size(); i < n; i++) {
                    GuardedRule<C, R> rule = group.orderedRules().get(i);
                    if (rule.guard().test(context)) {
                        matched = rule.target();
                        break;
                    }
                }
                cur = matched != null ? matched : group.fallback();
            }
        }
    }

    public R evaluatePayload(C context) {
        return evaluateCrisp(context).payload();
    }

    /**
     * Evaluates primary outcome plus smooth C2 transition weight when the context lies inside a
     * soft threshold band of the deepest active continuous branch.
     */
    public Evaluation<R> evaluate(C context) {
        return evalRecursive(root, context);
    }

    private Evaluation<R> evalRecursive(Node<C, R> node, C context) {
        if (node instanceof LeafNode<C, R> leaf) {
            return new Evaluation<>(leaf.ruleId(), leaf.payload(), null, null, 0.0);
        }
        if (node instanceof PriorityGroupNode<C, R> group) {
            for (int i = 0, n = group.orderedRules().size(); i < n; i++) {
                GuardedRule<C, R> rule = group.orderedRules().get(i);
                if (rule.guard().test(context)) {
                    return evalRecursive(rule.target(), context);
                }
            }
            return evalRecursive(group.fallback(), context);
        }
        BranchNode<C, R> branch = (BranchNode<C, R>) node;
        if (branch.signedMarginOrNull() != null) {
            double margin = branch.signedMarginOrNull().applyAsDouble(context);
            boolean isTrue = margin >= 0.0;
            Evaluation<R> mainEval = evalRecursive(isTrue ? branch.whenTrue() : branch.whenFalse(), context);
            if (branch.halfBand() > 0.0 && Math.abs(margin) < branch.halfBand() && !mainEval.isBlended()) {
                LeafNode<C, R> opposite = evaluateSubtreeCrisp(isTrue ? branch.whenFalse() : branch.whenTrue(), context);
                if (!opposite.ruleId().equals(mainEval.ruleId())) {
                    // At margin == 0, blend weight to opposite is 0.5; at |margin| == halfBand, blend weight is 0.0.
                    double distRatio = Math.abs(margin) / branch.halfBand();
                    double weightOpposite = 0.5 * (1.0 - V6DeterministicHash.quinticSmoothstep(distRatio));
                    return new Evaluation<>(mainEval.ruleId(), mainEval.primary(),
                            opposite.ruleId(), opposite.payload(), weightOpposite);
                }
            }
            return mainEval;
        }
        boolean pass = branch.condition().test(context);
        return evalRecursive(pass ? branch.whenTrue() : branch.whenFalse(), context);
    }

    private LeafNode<C, R> evaluateSubtreeCrisp(Node<C, R> start, C context) {
        Node<C, R> cur = start;
        while (true) {
            if (cur instanceof LeafNode<C, R> leaf) return leaf;
            if (cur instanceof BranchNode<C, R> b) {
                boolean pass = b.signedMarginOrNull() != null
                        ? b.signedMarginOrNull().applyAsDouble(context) >= 0.0
                        : b.condition().test(context);
                cur = pass ? b.whenTrue() : b.whenFalse();
            } else if (cur instanceof PriorityGroupNode<C, R> g) {
                Node<C, R> matched = null;
                for (int i = 0, n = g.orderedRules().size(); i < n; i++) {
                    GuardedRule<C, R> r = g.orderedRules().get(i);
                    if (r.guard().test(context)) { matched = r.target(); break; }
                }
                cur = matched != null ? matched : g.fallback();
            }
        }
    }

    private static <C, R> int inspect(Node<C, R> node, Set<String> leaves) {
        if (node instanceof LeafNode<C, R> leaf) {
            leaves.add(leaf.ruleId());
            return 1;
        }
        if (node instanceof BranchNode<C, R> branch) {
            return 1 + inspect(branch.whenTrue(), leaves) + inspect(branch.whenFalse(), leaves);
        }
        PriorityGroupNode<C, R> group = (PriorityGroupNode<C, R>) node;
        int count = 1 + inspect(group.fallback(), leaves);
        for (GuardedRule<C, R> r : group.orderedRules()) {
            count += inspect(r.target(), leaves);
        }
        return count;
    }

    public static <C, R> LeafNode<C, R> leaf(String ruleId, R payload) {
        return new LeafNode<>(ruleId, payload);
    }

    public static <C, R> BranchNode<C, R> branch(String branchId, Predicate<C> condition,
                                                 Node<C, R> whenTrue, Node<C, R> whenFalse) {
        return new BranchNode<>(branchId, condition, null, 0.0, whenTrue, whenFalse);
    }

    public static <C, R> BranchNode<C, R> softThresholdBranch(String branchId,
                                                              ToDoubleFunction<C> signedMargin,
                                                              double halfBand,
                                                              Node<C, R> whenNonNegative,
                                                              Node<C, R> whenNegative) {
        return new BranchNode<>(branchId, c -> signedMargin.applyAsDouble(c) >= 0.0,
                signedMargin, halfBand, whenNonNegative, whenNegative);
    }

    public static <C, R> PriorityGroupNode<C, R> priorityGroup(String groupId,
                                                               List<GuardedRule<C, R>> rules,
                                                               Node<C, R> fallback) {
        return new PriorityGroupNode<>(groupId, rules, fallback);
    }
}
