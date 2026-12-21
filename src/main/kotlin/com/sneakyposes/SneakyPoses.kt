package com.sneakyposes

import com.sneakyposes.commands.SitCommand
import com.sneakyposes.commands.CrawlCommand
import com.sneakyposes.commands.PoseCommand
import com.sneakyposes.commands.SleepCommand
import com.sneakyposes.listeners.PoseListener
import com.sneakyposes.listeners.SitBlockClickListener
import com.sneakyposes.util.PoseManager
import com.sneakyposes.util.PoseType
import com.sneakyposes.util.SitClickRules
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.entity.Player

class SneakyPoses : JavaPlugin() {

	companion object {
		const val IDENTIFIER = "sneakyposes"
		lateinit var instance: SneakyPoses

		public fun log(message: String) {
			instance.logger.info(message)
		}
	}

	/**
     * Initializes the plugin instance during server load.
     */
    override fun onLoad() {
        instance = this
    }
    
    override fun onEnable() {
        instance = this
        saveDefaultConfig()

        SitClickRules.reload(config)

        // Register commands via CommandMap since they are Command objects, not Executors
        val commandMap = server.commandMap
        val knownCommands = commandMap.knownCommands
        
        // Remove conflicting commands to ensure ours take priority (e.g. over CMI)
        knownCommands.remove("sleep")
        knownCommands.remove("lay")
        knownCommands.remove("sit")
        knownCommands.remove("crawl")
        
        commandMap.register("sneakyposes", SitCommand())
        commandMap.register("sneakyposes", CrawlCommand())
        commandMap.register("sneakyposes", SleepCommand())
        commandMap.register("sneakyposes", PoseCommand())

        // Register listeners
        server.pluginManager.registerEvents(PoseListener(), this)
        server.pluginManager.registerEvents(SitBlockClickListener(), this)

        var syncCounter = 0
        // Synchronization: seat yaw and sleeping head rotation every tick, visibility every 20 ticks.
        server.scheduler.runTaskTimer(this, Runnable {
            syncCounter++
            val checkVisibility = syncCounter % 20 == 0

            PoseManager.getAllActivePoses().forEach { (uuid, pose) ->
                val player = server.getPlayer(uuid) ?: return@forEach
                if (pose.type == PoseType.SIT) {
                    // Both /sit and block-click seats follow yaw even while the rider is stationary.
                    val seat = player.vehicle
                    if (seat != null && seat.uniqueId in pose.entityUuids) {
                        seat.setRotation(player.location.yaw, 0f)
                    }
                    return@forEach
                }
                if (pose.type != PoseType.SLEEP || pose.npcEntity == null) return@forEach

                // 1. Sync Visibility for late-joiners (Every 20 ticks)
                if (checkVisibility) {
                    val playersInRange = player.world.getNearbyEntities(player.location, 48.0, 48.0, 48.0)
                        .filterIsInstance<Player>()
                    
                    playersInRange.forEach { viewer ->
                        if (viewer != player && !viewer.canSee(player)) return@forEach
                        if (!pose.viewerUuids.contains(viewer.uniqueId)) {
                            com.sneakyposes.util.PacketManager.sendNPCPacketsToPlayer(viewer, player, pose.npcEntity, pose.location)
                            pose.viewerUuids.add(viewer.uniqueId)
                        }
                    }
                }

                // 2. Held item and helmet on the NPC, when they change
                com.sneakyposes.util.NpcGear.tick(player, pose)

                // 3. Head rotation when it changes, and once a second for viewers who have just come near
                if (checkVisibility) pose.sentHeadYaw = null
                com.sneakyposes.util.PacketManager.updateNPCHeadRotation(player, pose, pose.npcEntity)
            }
        }, 1L, 1L)

        // Clean up stranded seats (any entity type) and barrier markers from crashes
        for (world in server.worlds) {
            for (entity in world.entities.toList()) {
                if (entity.scoreboardTags.contains("SneakyPosesSeat")) {
                    entity.remove()
                    continue
                }
                if (entity.scoreboardTags.contains("SneakyPosesBarrierMarker")) {
                    val loc = entity.location.block.location
                    if (loc.block.type == org.bukkit.Material.BARRIER) {
                        loc.block.type = org.bukkit.Material.AIR
                    }
                    entity.remove()
                }
            }
        }



        // Register PlaceholderAPI expansion if available
        if (server.pluginManager.isPluginEnabled("PlaceholderAPI")) {
            SneakyPosesExpansion().register()
            logger.info("PlaceholderAPI found — placeholders registered.")
        }

        logger.info("SneakyPoses plugin has been enabled!")
    }
    
    override fun onDisable() {
        // Clean up all active poses (blocks, entities, NPCs) globally
        com.sneakyposes.listeners.PoseListenerCleanup.cleanupAll()
        logger.info("SneakyPoses plugin has been disabled!")
    }
    
}
