package com.sneakyposes.util

import org.bukkit.FluidCollisionMode
import org.bukkit.Location
import org.bukkit.util.Vector

/** /sit is refused when the ground is more than [MAX_DROP] blocks below the feet (or there is none). */
object SitHeightRule {
    const val MAX_DROP = 5.0
    const val MESSAGE = "You can't sit more than 5 blocks above the ground."

    /** [drop] = blocks from the feet down to the first solid block, or null when there is no ground (void). */
    fun allowed(drop: Double?): Boolean = drop != null && drop <= MAX_DROP

    /** Blocks from [feet] down to the first collidable block, or null if none within a little over [MAX_DROP]. */
    fun measureDrop(feet: Location): Double? {
        val world = feet.world ?: return null
        val hit = world.rayTraceBlocks(
            feet.clone().add(0.0, 0.01, 0.0), Vector(0.0, -1.0, 0.0), MAX_DROP + 2.0,
            FluidCollisionMode.NEVER, true
        ) ?: return null
        return (feet.y - hit.hitPosition.y).coerceAtLeast(0.0)
    }

    fun allowedAt(feet: Location): Boolean = allowed(measureDrop(feet))
}
