package com.sneakyposes.api

import com.sneakyposes.commands.SleepCommand
import com.sneakyposes.listeners.PoseListenerCleanup
import com.sneakyposes.util.PoseHolds
import com.sneakyposes.util.PoseManager
import com.sneakyposes.util.PoseType
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/**
 * For other plugins (main thread only; safe to call by reflection, everything is static with Bukkit types). A player can be laid down as
 * /lay does it, and held in a pose: until they're released they can't get out of it by sneaking, a pose command or
 * getting off, and damage doesn't end it. Dying, teleporting and logging out always do, and so does the holding plugin being disabled.
 */
object SneakyPosesApi {

    private val sleep = SleepCommand()

    /** Lies down at exactly that spot, feet first the way its yaw says (to the nearest quarter turn). false: it didn't work. */
    @JvmStatic
    fun lay(player: Player, at: Location): Boolean {
        if (PoseHolds.held(player)) return false
        if (PoseManager.isPosing(player)) PoseListenerCleanup.cleanupPose(player, relocate = false)
        sleep.applyPose(player, player, at.clone(), exact = true)
        return isLaying(player)
    }

    /** Whether they lie: /lay, /sleep or [lay]. */
    @JvmStatic
    fun isLaying(player: Player): Boolean = PoseManager.getPose(player)?.type == PoseType.SLEEP

    /** Where their body lies: at the neck, the yaw going from the feet to the head. Null: they don't lie. */
    @JvmStatic
    fun body(player: Player): Location? =
        PoseManager.getPose(player)?.takeIf { it.type == PoseType.SLEEP }?.location?.clone()

    /** Holds them in the pose they're in. false: they're in none. */
    @JvmStatic
    fun hold(player: Player, by: Plugin): Boolean {
        if (!PoseManager.isPosing(player)) return false
        PoseHolds.hold(player, by)
        return true
    }

    /** That plugin doesn't hold them any more. They stay in the pose until they get up themselves. */
    @JvmStatic
    fun release(player: Player, by: Plugin) = PoseHolds.release(player, by)

    @JvmStatic
    fun isHeld(player: Player): Boolean = PoseHolds.held(player)

    /** Ends whatever pose they're in, somewhere they can stand. Nothing while they're held. */
    @JvmStatic
    fun getUp(player: Player) {
        if (!PoseHolds.held(player)) PoseListenerCleanup.cleanupPose(player)
    }
}
