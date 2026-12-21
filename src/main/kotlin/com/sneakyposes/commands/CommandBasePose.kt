package com.sneakyposes.commands

import com.sneakyposes.SneakyPoses
import com.sneakyposes.util.CommandUtility
import com.sneakyposes.util.PoseManager
import com.sneakyposes.util.PoseType
import org.bukkit.Location
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/**
 * Shared base for all pose commands (sit, sleep, crawl).
 *
 * Argument order: /cmd [true|false|toggle] [playerName] [world,x,y,z]
 *
 * Rules:
 *  - Slot 0: only `true`, `false`, or `toggle` (omit from a player to mean toggle)
 *  - Slot 1: player name when present; slot 2: `world,x,y,z` or `world,x,y,z,yaw` when present
 *    (the five-part form is an exact spot: /sleep keeps its x/z and yaw instead of centring on the block)
 *  - Targeting another player requires sneakyposes.others (or console)
 *  - A custom world,x,y,z requires sneakyposes.others (or console)
 *  - Console must supply at least [true|false|toggle] and [playerName]
 */
abstract class CommandBasePose(name: String) : org.bukkit.command.Command(name) {

    companion object {
        const val OTHERS_PERMISSION = "${SneakyPoses.IDENTIFIER}.others"

        private val STATE_VALUES = setOf("true", "false", "toggle")
    }

    /**
     * Apply the pose to the resolved target at the resolved location.
     * Called only when we have confirmed we want to START the pose.
     * [exact] is true when the caller gave a five-part `world,x,y,z,yaw` location.
     */
    abstract fun applyPose(sender: CommandSender, target: Player, location: Location, exact: Boolean)

    /**
     * The PoseType this command manages — used for toggle detection.
     */
    abstract val poseType: PoseType

    override fun execute(sender: CommandSender, commandLabel: String, args: Array<out String>): Boolean {
        // ── Base permission ──────────────────────────────────────────────
        val perm = "${SneakyPoses.IDENTIFIER}.$name"
        if (!sender.hasPermission(perm)) {
            sender.sendMessage("No permission.")
            return true
        }

        // ── Parse args into (toggle, target, location) ───────────────────
        val senderIsPlayer = sender is Player
        val hasOthers = sender.hasPermission(OTHERS_PERMISSION)

        var wantActive: Boolean? = null  // null = toggle
        var argOffset = 0

        if (args.isNotEmpty()) {
            val first = args[0].lowercase()
            if (first !in STATE_VALUES) {
                sender.sendMessage("Usage: /$name [true|false|toggle] [<player>] [world,x,y,z]")
                return true
            }
            wantActive = when (first) {
                "true"   -> true
                "false"  -> false
                else     -> null // "toggle"
            }
            argOffset = 1
        }

        val remainingArgs = args.drop(argOffset).toTypedArray()

        val target: Player
        val location: Location
        val explicitLocation: Boolean
        var exact = false

        when {
            remainingArgs.isEmpty() -> {
                if (!senderIsPlayer) {
                    sender.sendMessage("Console usage: /$name [true|false|toggle] <player> [world,x,y,z]")
                    return true
                }
                target = sender as Player
                location = target.location
                explicitLocation = false
            }
            remainingArgs.size == 1 -> {
                val resolved = CommandUtility.parsePlayer(remainingArgs[0])
                    ?: run {
                        sender.sendMessage("Unknown player: '${remainingArgs[0]}'")
                        return true
                    }
                val isSelf = senderIsPlayer && (sender as Player).uniqueId == resolved.uniqueId
                if (!isSelf && !hasOthers) {
                    sender.sendMessage("You don't have permission to pose other players.")
                    return true
                }
                target = resolved
                location = target.location
                explicitLocation = false
            }
            remainingArgs.size == 2 -> {
                val resolved = CommandUtility.parsePlayer(remainingArgs[0])
                    ?: run {
                        sender.sendMessage("Unknown player: '${remainingArgs[0]}'")
                        return true
                    }
                val isSelf = senderIsPlayer && (sender as Player).uniqueId == resolved.uniqueId
                if (!isSelf && !hasOthers) {
                    sender.sendMessage("You don't have permission to pose other players.")
                    return true
                }
                target = resolved
                location = CommandUtility.parseLocation(remainingArgs[1])
                    ?: run {
                        sender.sendMessage("Invalid location format. Use: world,x,y,z or world,x,y,z,yaw")
                        return true
                    }
                if (senderIsPlayer && !hasOthers) {
                    sender.sendMessage("You don't have permission to specify a custom location.")
                    return true
                }
                explicitLocation = true
                exact = CommandUtility.isExactLocation(remainingArgs[1])
            }
            else -> {
                sender.sendMessage("Too many arguments. Use: /$name [true|false|toggle] [<player>] [world,x,y,z]")
                return true
            }
        }

        // Another plugin holds them in their pose: no command gets them out of it
        if (com.sneakyposes.util.PoseHolds.held(target)) return true

        // ── Resolve toggle intent ─────────────────────────────────────────
        val existingPose = PoseManager.getPose(target)
        val currentlyActive = existingPose?.type == poseType

        val shouldActivate = when (wantActive) {
            true  -> true
            false -> false
            null  -> !currentlyActive  // toggle
        }

        // ── Apply ─────────────────────────────────────────────────────────
        
        // If we want to STOP or TOGGLE OFF
        if (!shouldActivate) {
            if (currentlyActive) {
                com.sneakyposes.listeners.PoseListenerCleanup.cleanupPose(target)
                if (sender != target) sender.sendMessage("Stopped ${name}ing for ${target.name}.")
            }
            return true
        }

        // If we want to START (or RESTART) the pose
        // Clean up ANY existing pose first; the new pose handles positioning.
        if (existingPose != null) {
            com.sneakyposes.listeners.PoseListenerCleanup.cleanupPose(target, relocate = false)
        }

        val applyLocation = if (explicitLocation) location else target.location.clone()
        applyPose(sender, target, applyLocation, exact)
        return true
    }

    override fun tabComplete(sender: CommandSender, alias: String, args: Array<out String>): List<String> {
        val hasOthers = sender.hasPermission(OTHERS_PERMISSION)
        val senderIsPlayer = sender is Player
        val suggestPlayers = hasOthers || !senderIsPlayer
        val suggestLocation = hasOthers || !senderIsPlayer

        val currentIndex = args.size - 1
        val current = args.lastOrNull() ?: ""

        return when (currentIndex) {
            0 -> listOf("true", "false", "toggle")
                .filter { it.startsWith(current, ignoreCase = true) }
            1 -> {
                if (!suggestPlayers) return emptyList()
                org.bukkit.Bukkit.getOnlinePlayers()
                    .map { it.name }
                    .filter { it.startsWith(current, ignoreCase = true) }
            }
            2 -> {
                if (!suggestLocation) return emptyList()
                if (current.isEmpty()) listOf("<world,x,y,z>") else emptyList()
            }
            else -> emptyList()
        }
    }
}
