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
import org.bukkit.entity.Player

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
            val safeLoc = findSafeLocation(player.location)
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
            PacketManager.removeSleepNPC(player, pose.npcId, pose.npcUuid, bedLoc)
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
                    PacketManager.removeSleepNPC(player, pose.npcId, pose.npcUuid, pose.blocks.firstOrNull())
                }
            }
        }
    }

    fun findSafeLocation(start: org.bukkit.Location): org.bukkit.Location {
        val world = start.world
        val blockLoc = start.block.location
        val yOffsets = listOf(0, 1, 2, 3, -1, -2)

        for (radius in 0..2) {
            for (yOff in yOffsets) {
                for (x in -radius..radius) {
                    for (z in -radius..radius) {
                        if (radius == 0 || Math.abs(x) == radius || Math.abs(z) == radius) {
                            val b1 = blockLoc.clone().add(x.toDouble(), yOff.toDouble(), z.toDouble()).block
                            val b2 = b1.getRelative(org.bukkit.block.BlockFace.UP)
                            if (!b1.type.isSolid && !b2.type.isSolid) {
                                return org.bukkit.Location(world, b1.x + 0.5, b1.y.toDouble(), b1.z + 0.5, start.yaw, start.pitch)
                            }
                        }
                    }
                }
            }
        }
        return start.clone().add(0.0, 1.0, 0.0)
    }
}
