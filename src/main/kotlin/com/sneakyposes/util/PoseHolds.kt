package com.sneakyposes.util

import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.util.UUID

/** Who's held in their pose, and by which plugins ([com.sneakyposes.api.SneakyPosesApi]). It ends with the pose. */
object PoseHolds {

    private val holds = HoldBook()

    fun hold(player: Player, by: Plugin) = holds.hold(player.uniqueId, by.name)

    fun release(player: Player, by: Plugin) = holds.release(player.uniqueId, by.name)

    fun held(player: Player): Boolean = holds.held(player.uniqueId)

    /** The pose is over. */
    fun ended(player: Player) = holds.ended(player.uniqueId)

    fun disabled(plugin: Plugin) = holds.disabled(plugin.name)
}

/** The bookkeeping of [PoseHolds]. */
class HoldBook {

    private val by = mutableMapOf<UUID, MutableSet<String>>()

    fun hold(who: UUID, plugin: String) {
        by.getOrPut(who) { mutableSetOf() }.add(plugin)
    }

    fun release(who: UUID, plugin: String) {
        val names = by[who] ?: return
        names.remove(plugin)
        if (names.isEmpty()) by.remove(who)
    }

    fun held(who: UUID): Boolean = who in by

    fun ended(who: UUID) {
        by.remove(who)
    }

    fun disabled(plugin: String) = by.keys.toList().forEach { release(it, plugin) }
}
