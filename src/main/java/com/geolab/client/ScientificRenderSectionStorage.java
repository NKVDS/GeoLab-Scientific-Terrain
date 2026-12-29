package com.geolab.client;

import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import net.minecraft.client.RotatingSectionStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

/** Retains a bounded but taller occlusion window for the 8192-block terrain world. */
public final class ScientificRenderSectionStorage<T extends RotatingSectionStorage.Value>
        extends RotatingSectionStorage<T> {
    private static final int MAX_VERTICAL_WINDOW_SECTIONS = 112;
    private final Object[] values;
    private final int viewRadius;
    private final int worldMinSectionY;
    private final int worldMaxSectionY;
    private final int worldSectionCount;
    private final int width;
    private final int depth;
    private volatile Window window;

    public ScientificRenderSectionStorage(int radius, int minY, int maxY, ValueCreator<T> creator) {
        // The pinned superclass permits an empty span; all public storage operations are overridden.
        super(0, 0, -1, (index, node) -> { throw new IllegalStateException("Empty base storage"); });
        if (radius < 0 || maxY < minY) throw new IllegalArgumentException("Invalid render section bounds");
        viewRadius = radius;
        worldMinSectionY = minY;
        worldMaxSectionY = maxY;
        worldSectionCount = Math.addExact(Math.subtractExact(maxY, minY), 1);
        width = Math.addExact(Math.multiplyExact(radius, 2), 1);
        depth = Math.min(worldSectionCount, Math.max(width,
                Math.min(Math.multiplyExact(width, 6), MAX_VERTICAL_WINDOW_SECTIONS)));
        values = new Object[Math.multiplyExact(Math.multiplyExact(width, width), depth)];
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < depth; y++) {
                for (int z = 0; z < width; z++) {
                    int index = index(x, y, z);
                    int sectionY = minY + Math.floorMod(y - minY, depth);
                    values[index] = creator.createValue(index, SectionPos.asLong(x, sectionY, z));
                }
            }
        }
    }

    @Override public boolean repositionCenter(SectionPos center) {
        Window previous = window;
        if (previous != null && previous.center().equals(center)) return false;
        int lowY = Math.clamp(center.y() - (depth - 1) / 2, worldMinSectionY, worldMaxSectionY - depth + 1);
        int lowX = center.x() - viewRadius;
        int lowZ = center.z() - viewRadius;
        for (int slotX = 0; slotX < width; slotX++) {
            int x = lowX + Math.floorMod(slotX - lowX, width);
            for (int slotZ = 0; slotZ < width; slotZ++) {
                int z = lowZ + Math.floorMod(slotZ - lowZ, width);
                if (previous == null || Math.abs((long) x - previous.center().x()) > viewRadius
                        || Math.abs((long) z - previous.center().z()) > viewRadius) {
                    repositionColumn(x, z, lowY, lowY + depth - 1);
                } else if (lowY != previous.lowY()) {
                    repositionColumn(x, z, lowY, Math.min(lowY + depth - 1, previous.lowY() - 1));
                    repositionColumn(x, z, Math.max(lowY, previous.lowY() + depth), lowY + depth - 1);
                }
            }
        }
        window = new Window(center, lowY);
        return true;
    }

    private void repositionColumn(int x, int z, int firstY, int lastY) {
        for (int y = firstY; y <= lastY; y++) {
            T value = value(index(Math.floorMod(x, width), Math.floorMod(y, depth), Math.floorMod(z, width)));
            long node = SectionPos.asLong(x, y, z);
            if (value.getSectionNode() != node) value.setSectionNode(node);
        }
    }

    @Override public T getValueAt(BlockPos pos) { return getValue(SectionPos.asLong(pos)); }
    @Override public T getValue(long node) { return getValue(SectionPos.x(node), SectionPos.y(node), SectionPos.z(node)); }
    @Override public T getValue(int x, int y, int z) {
        Window current = window;
        if (current == null || y < current.lowY() || y >= current.lowY() + depth
                || Math.abs((long) x - current.center().x()) > viewRadius
                || Math.abs((long) z - current.center().z()) > viewRadius) return null;
        T value = value(index(Math.floorMod(x, width), Math.floorMod(y, depth), Math.floorMod(z, width)));
        return value.getSectionNode() == SectionPos.asLong(x, y, z) ? value : null;
    }

    @Override public int radius() { return viewRadius; }
    public int verticalDepth() { return depth; }
    public int verticalLowSection() { return window == null ? worldMinSectionY : window.lowY(); }
    @Override public int minY() { return worldMinSectionY; }
    @Override public int maxY() { return worldMaxSectionY; }
    // ViewArea passes these full world bounds to Octree; returning the window height would misplace it.
    @Override public int height() { return worldSectionCount; }
    @Override public SectionPos centerSectionPos() {
        Window current = window;
        return current == null ? SectionPos.of(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE) : current.center();
    }
    @Override public int size() { return values.length; }

    @Override public Iterator<T> iterator() {
        return new Iterator<>() {
            private int next;
            @Override public boolean hasNext() { return next < values.length; }
            @Override public T next() {
                if (!hasNext()) throw new NoSuchElementException();
                return value(next++);
            }
        };
    }
    @Override public void forEach(Consumer<? super T> action) {
        for (int i = 0; i < values.length; i++) action.accept(value(i));
    }
    @Override public Spliterator<T> spliterator() {
        return Spliterators.spliterator(iterator(), values.length, Spliterator.SIZED | Spliterator.SUBSIZED);
    }

    private int index(int x, int y, int z) { return (z * depth + y) * width + x; }
    @SuppressWarnings("unchecked") private T value(int index) { return (T) values[index]; }
    private record Window(SectionPos center, int lowY) {}
}
