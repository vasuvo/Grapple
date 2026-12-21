package io.terslenk.grapple.render;

import io.terslenk.grapple.config.GrappleSettings;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws one rope as a chain of thin, stretched {@link BlockDisplay} entities along a
 * {@link RopeCurve}.
 *
 * <p>Each segment is a unit block scaled to {@code thickness x thickness x length}, rotated so its
 * local +Z axis points along the segment, and teleported to the segment's start point. One-tick
 * teleport/transform interpolation makes the motion look smooth on the client.
 *
 * <p>The displays are non-persistent, so they are never saved to disk; if the server crashes
 * mid-swing, no stray rope entities are left behind.
 */
public final class RopeRenderer {

    /** Extra length per segment so neighbouring segments overlap and don't show gaps at bends. */
    private static final float SEGMENT_OVERLAP = 0.04f;
    /** View range multiplier (1.0 = 64 blocks). */
    private static final float VIEW_RANGE = 2.0f;
    private static final Vector3f FORWARD = new Vector3f(0.0f, 0.0f, 1.0f);

    private final List<BlockDisplay> segments;
    private final float thickness;
    private final World world;

    private RopeRenderer(World world, List<BlockDisplay> segments, float thickness) {
        this.world = world;
        this.segments = segments;
        this.thickness = thickness;
    }

    /** Spawns the rope's display entities at {@code at}. Call {@link #render} immediately after. */
    public static RopeRenderer spawn(Location at, GrappleSettings settings) {
        return spawn(at, settings, settings.hook().maxRange());
    }

    /** As {@link #spawn(Location, GrappleSettings)}, for a hook with this range (ATDisc C10: longer with a range bonus). */
    public static RopeRenderer spawn(Location at, GrappleSettings settings, double maxRange) {
        GrappleSettings.Visuals visuals = settings.visuals();
        BlockData block = visuals.ropeMaterial().createBlockData();
        // The rope can extend far from the entity's own position, so enlarge the culling box to
        // cover the longest possible rope; otherwise clients hide it when its origin is off-screen.
        float cullSize = (float) maxRange * 2.0f;

        List<BlockDisplay> list = new ArrayList<>(visuals.segments());
        for (int i = 0; i < visuals.segments(); i++) {
            list.add(at.getWorld().spawn(at, BlockDisplay.class, d -> {
                d.setBlock(block);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setPersistent(false);
                d.setTeleportDuration(1);
                d.setInterpolationDuration(1);
                d.setViewRange(VIEW_RANGE);
                d.setDisplayWidth(cullSize);
                d.setDisplayHeight(cullSize);
            }));
        }
        return new RopeRenderer(at.getWorld(), list, visuals.thickness());
    }

    /**
     * Repositions every segment along the curve from {@code start} through {@code control} to
     * {@code end}.
     */
    public void render(Vector start, Vector control, Vector end) {
        if (end.clone().subtract(start).length() < 0.001) {
            return;
        }
        float half = thickness * 0.5f;
        Vector prev = start;
        int n = segments.size();
        for (int i = 0; i < n; i++) {
            Vector next = RopeCurve.point(start, control, end, (double) (i + 1) / n);
            Vector seg = next.clone().subtract(prev);
            double len = seg.length();
            if (len > 1.0E-4) {
                BlockDisplay bd = segments.get(i);
                Vector3f dir = new Vector3f((float) (seg.getX() / len), (float) (seg.getY() / len), (float) (seg.getZ() / len));
                Quaternionf rot = new Quaternionf().rotationTo(FORWARD, dir);
                // Centre the block's cross-section on the curve instead of hanging off one corner.
                Vector3f shift = new Vector3f(-half, -half, 0.0f).rotate(rot);
                bd.setTransformation(new Transformation(
                        shift, rot, new Vector3f(thickness, thickness, (float) len + SEGMENT_OVERLAP), new Quaternionf()));
                bd.setInterpolationDelay(0);
                bd.teleport(prev.toLocation(world));
            }
            prev = next;
        }
    }

    public World world() {
        return world;
    }

    /** False if any segment was removed externally (e.g. {@code /kill @e}); the rope should then be discarded. */
    public boolean isIntact() {
        for (BlockDisplay bd : segments) {
            if (!bd.isValid()) {
                return false;
            }
        }
        return true;
    }

    /** Removes all segment entities. Safe to call more than once. */
    public void remove() {
        segments.forEach(BlockDisplay::remove);
    }
}
