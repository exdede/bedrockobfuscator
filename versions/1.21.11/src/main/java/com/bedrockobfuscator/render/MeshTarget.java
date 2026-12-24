package com.bedrockobfuscator.render;

import net.minecraft.world.level.block.state.BlockState;

/**
 * Implemented (via mixin) by every render snapshot we hook — vanilla's
 * {@code RenderSectionRegion} and Sodium's {@code LevelSlice}. It lets the
 * shared decision logic in {@link RenderState#decide} peek at the real block
 * states around a position without knowing which renderer it is running under.
 *
 * <p>The odd method name carries the mod prefix on purpose: it is merged into
 * third-party classes, so it must never collide with a method they already have.
 */
public interface MeshTarget {

    /** The real (snapshot) block at these coordinates. Only while {@link MeshProbe#PROBING} is set. */
    BlockState bedrockobfuscator$stateAt(int x, int y, int z);
}
