package com.geolab.worldgen.height.lighting;

import com.geolab.worldgen.height.TallWorldSectionBounds;
import com.geolab.worldgen.height.TallWorldSpec;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;

/**
 * Instance-owned, lossless block-light work keys for the scientific recipe.
 *
 * <p>No value in this class is a vanilla packed block long. A future engine
 * adapter keeps {@link Node} intact through its queue, propagation and
 * storage calls; passing one through {@code BlockPos.asLong()} loses Y bits.
 * The scientific-only block-light pipeline consumes this queue. Sky light
 * remains separate and the world-admission gate remains closed.</p>
 */
public final class TallBlockLightNodes {
    private final int minLightY;
    private final int maxLightY;
    private final HashSet<Node> checks = new HashSet<>();
    private final ArrayDeque<Node> checkOrder = new ArrayDeque<>();
    private final ArrayDeque<Propagation> increases = new ArrayDeque<>();
    private final ArrayDeque<Propagation> decreases = new ArrayDeque<>();

    public TallBlockLightNodes(TallWorldSpec recipe) {
        Objects.requireNonNull(recipe, "recipe");
        if (!recipe.appliesToScientificRegionPreset()) {
            throw new IllegalArgumentException("Only the scientific-region recipe owns this queue");
        }
        this.minLightY = Math.multiplyExact(TallWorldSectionBounds.firstLightSectionY(recipe), 16);
        this.maxLightY = Math.addExact(
                Math.multiplyExact(TallWorldSectionBounds.lastLightSectionY(recipe), 16), 15);
    }

    /** Deduplicates the complete three-coordinate identity, never its vanilla long. */
    public void check(BlockPos position) {
        Node node = node(position);
        if (checks.add(node)) checkOrder.addLast(node);
    }

    public Node pollCheck() {
        Node node = checkOrder.pollFirst();
        if (node != null) checks.remove(node);
        return node;
    }

    public void increase(Node node, long entry) {
        increases.addLast(new Propagation(validate(node), entry));
    }

    public void decrease(Node node, long entry) {
        decreases.addLast(new Propagation(validate(node), entry));
    }

    public Propagation pollIncrease() {
        return increases.pollFirst();
    }

    public Propagation pollDecrease() {
        return decreases.pollFirst();
    }

    public boolean hasWork() {
        return !checks.isEmpty() || !increases.isEmpty() || !decreases.isEmpty();
    }

    public Node node(BlockPos position) {
        Objects.requireNonNull(position, "position");
        return validate(new Node(position.getX(), position.getY(), position.getZ()));
    }

    public boolean containsY(int blockY) {
        return blockY >= minLightY && blockY <= maxLightY;
    }

    public Node offset(Node node, Direction direction) {
        Objects.requireNonNull(direction, "direction");
        validate(node);
        return validate(new Node(
                Math.addExact(node.x(), direction.getStepX()),
                Math.addExact(node.y(), direction.getStepY()),
                Math.addExact(node.z(), direction.getStepZ())));
    }

    private Node validate(Node node) {
        Objects.requireNonNull(node, "node");
        if (node.y() < minLightY || node.y() > maxLightY) {
            throw new IllegalArgumentException("Block-light Y outside scientific light halo: " + node.y());
        }
        return node;
    }

    /** Complete block position; never implicitly convertible to a vanilla packed long. */
    public record Node(int x, int y, int z) {
        public Node {
            // Explicitly forbid SectionPos wrapping even for nodes constructed
            // without the recipe-owned queue. The +/-30M border fits easily.
            if ((x >> 4) < -(1 << 21) || (x >> 4) >= (1 << 21)
                    || (z >> 4) < -(1 << 21) || (z >> 4) >= (1 << 21)
                    || (y >> 4) < -(1 << 19) || (y >> 4) >= (1 << 19)) {
                throw new IllegalArgumentException("Block-light coordinates outside lossless SectionPos range");
            }
        }

        public BlockPos blockPos() {
            return new BlockPos(x, y, z);
        }

        /** Section long is safe here: it encodes SECTION coordinates, not block Y. */
        public long sectionLong() {
            return SectionPos.asLong(x >> 4, y >> 4, z >> 4);
        }

        public int localX() { return x & 15; }
        public int localY() { return y & 15; }
        public int localZ() { return z & 15; }
    }

    public record Propagation(Node node, long entry) {
    }
}
