package com.sneakyposes.listeners

import com.sneakyposes.SneakyPoses
import com.sneakyposes.util.CrawlManager
import com.sneakyposes.util.NpcGear
import com.sneakyposes.util.PacketManager
import com.sneakyposes.util.PoseHolds
import com.sneakyposes.util.PoseManager
import com.sneakyposes.util.PoseType
import com.sneakyutils.util.PlayerUtil
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import org.bukkit.util.BoundingBox

/**
 * Shared cleanup logic accessible from both PoseListener and CommandBasePose.
 * Every pose must end here on quit, death, world change, teleport and disable; add new exit paths here.
 */
object PoseListenerCleanup {

    fun cleanupPose(player: Player, relocate: Boolean = true) {
        val pose = PoseManager.removePose(player) ?: return
        PoseHolds.ended(player)

        if (pose.type == PoseType.CRAWL) {
            CrawlManager.stop(player)
        } else {
            PlayerUtil.reveal(SneakyPoses.instance, player)
            player.leaveVehicle()
        }
        NpcGear.forget(player.uniqueId)

        if (pose.type == PoseType.SLEEP) {
            val restoreLoc = pose.location.clone()
            // pose.location uses the NPC's 180°-rotated yaw; wake facing the original direction
            restoreLoc.yaw = pose.wakeYaw ?: player.location.yaw
            restoreLoc.pitch = player.location.pitch
            player.teleport(restoreLoc)
        }

        if (relocate && pose.type != PoseType.CRAWL) {
            val safeLoc = standUpSpot(player.location, pose.location)
            Bukkit.getScheduler().runTask(com.sneakyposes.SneakyPoses.instance, Runnable {
                player.teleport(safeLoc)
            })
        }

        pose.entityUuids.forEach { uuid ->
            Bukkit.getEntity(uuid)?.remove()
        }

        pose.blocks.forEach { loc ->
            PacketManager.clearBlockChange(player, loc)
        }

        if (pose.type == PoseType.SLEEP && pose.npcId != null && pose.npcUuid != null) {
            val bedLoc = pose.blocks.firstOrNull()
            PacketManager.removeSleepNPC(player, pose.npcId, pose.npcUuid, pose.viewerUuids, bedLoc)
        }
    }

    fun cleanupAll() {
        CrawlManager.stopAll()

        val poses = PoseManager.getAllActivePoses()
        poses.forEach { (uuid, pose) ->
            pose.entityUuids.forEach { eUuid ->
                Bukkit.getEntity(eUuid)?.remove()
            }

            val player = Bukkit.getPlayer(uuid)
            NpcGear.forget(uuid)
            if (player != null) {
                PlayerUtil.reveal(SneakyPoses.instance, player)
                if (pose.type == PoseType.CRAWL) {
                    CrawlManager.clearCrawlPose(player)
                }
                if (pose.type == PoseType.SLEEP && pose.npcId != null && pose.npcUuid != null) {
                    PacketManager.removeSleepNPC(player, pose.npcId, pose.npcUuid, pose.viewerUuids, pose.blocks.firstOrNull())
                }
            }
        }
    }

    /**
     * Where a player at [here] stands up from a pose taken at [posed]: the same spot, unless it's blocked by now (or
     * is inside a block, as with a clicked slab) or the player has since been moved away from it.
     */
    fun standUpSpot(here: Location, posed: Location): Location {
        val near = here.world == posed.world && here.distanceSquared(posed) < 4.0
        // Only as tall as a crawling player: someone who crawled in has no headroom.
        if (near && !posed.world.hasCollisionsIn(BoundingBox.of(posed.clone().add(0.0, 0.3, 0.0), 0.28, 0.28, 0.28))) {
            return posed.clone().apply { yaw = here.yaw; pitch = here.pitch }
        }
        return findSafeLocation(here)
    }

    /**
     * The nearest standing room that [start] leads to through open blocks, at most 2 blocks to the side, 3 up and
     * 2 down. [start] itself if there is none, so nobody ends up on the other side of a wall, floor or ceiling.
     */
    fun findSafeLocation(start: Location): Location {
        val origin = start.block
        // On a slab or stair the player is in the same block as the seat, and the way out is the block above.
        val from = listOf(origin, origin.getRelative(BlockFace.UP)).firstOrNull { !it.type.isSolid } ?: return start.clone()

        val seen = hashSetOf(Triple(from.x, from.y, from.z))
        val queue = ArrayDeque(listOf(from))
        while (queue.isNotEmpty()) {
            val block = queue.removeFirst()
            if (!block.getRelative(BlockFace.UP).type.isSolid) {
                return Location(start.world, block.x + 0.5, block.y.toDouble(), block.z + 0.5, start.yaw, start.pitch)
            }
            for (face in SIDES) {
                val next = block.getRelative(face)
                if (next.x - origin.x !in -2..2 || next.y - origin.y !in -2..3 || next.z - origin.z !in -2..2) continue
                if (seen.add(Triple(next.x, next.y, next.z)) && !next.type.isSolid) queue += next
            }
        }
        return start.clone()
    }

    private val SIDES = listOf(
        BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN
    )
}
