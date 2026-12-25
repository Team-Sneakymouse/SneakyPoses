package com.sneakyposes

import com.sneakyposes.listeners.PoseListenerCleanup
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.util.BoundingBox
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class StandUpSpotTest {

    private val solid = mock(Material::class.java).also { `when`(it.isSolid).thenReturn(true) }
    private val open = mock(Material::class.java)

    /** A world where [isSolid] says which blocks are solid. */
    private fun world(isSolid: (Int, Int, Int) -> Boolean): World {
        val world = mock(World::class.java)
        val blocks = HashMap<Triple<Int, Int, Int>, Block>()
        fun at(x: Int, y: Int, z: Int): Block = blocks.getOrPut(Triple(x, y, z)) {
            val type = if (isSolid(x, y, z)) solid else open
            val block = mock(Block::class.java)
            `when`(block.x).thenReturn(x)
            `when`(block.y).thenReturn(y)
            `when`(block.z).thenReturn(z)
            `when`(block.type).thenReturn(type)
            `when`(block.location).thenAnswer { Location(world, x.toDouble(), y.toDouble(), z.toDouble()) }
            `when`(block.getRelative(any(BlockFace::class.java))).thenAnswer {
                val face = it.getArgument<BlockFace>(0)
                at(x + face.modX, y + face.modY, z + face.modZ)
            }
            block
        }
        `when`(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenAnswer {
            at(it.getArgument(0), it.getArgument(1), it.getArgument(2))
        }
        `when`(world.getBlockAt(any(Location::class.java))).thenAnswer {
            val l = it.getArgument<Location>(0)
            at(l.blockX, l.blockY, l.blockZ)
        }
        return world
    }

    private fun assertSpot(x: Double, y: Double, z: Double, found: Location) =
        assertEquals(Triple(x, y, z), Triple(found.x, found.y, found.z))

    @Test
    fun `a low gap does not lead to the room above its ceiling`() {
        // Floor at 63, open gap at 64 all around, ceiling at 65, room above that.
        val world = world { _, y, _ -> y <= 63 || y == 65 }
        assertSpot(0.5, 64.1, 0.5, PoseListenerCleanup.findSafeLocation(Location(world, 0.5, 64.1, 0.5)))
    }

    @Test
    fun `a wall next to the seat is not crossed`() {
        // One open block at 0,64,0 in solid rock, with a room on the other side of the wall at x = 1.
        val world = world { x, y, z -> !(x == 0 && y == 64 && z == 0) && !(x == 2 && y in 64..65) }
        assertSpot(0.5, 64.1, 0.5, PoseListenerCleanup.findSafeLocation(Location(world, 0.5, 64.1, 0.5)))
    }

    @Test
    fun `standing up from a slab under a low ceiling does not drop through the floor`() {
        // Sitting on a slab at 64 with one open block above it, a ceiling at 66 and a cellar below.
        val world = world { x, y, z -> !(x == 0 && z == 0 && y == 65) && y !in 60..63 && y < 67 }
        assertSpot(0.5, 64.6, 0.5, PoseListenerCleanup.findSafeLocation(Location(world, 0.5, 64.6, 0.5)))
    }

    @Test
    fun `standing up from a slab in the open stands on it`() {
        val world = world { x, y, z -> y <= 63 || (x == 0 && y == 64 && z == 0) }
        assertSpot(0.5, 65.0, 0.5, PoseListenerCleanup.findSafeLocation(Location(world, 0.5, 64.6, 0.5)))
    }

    @Test
    fun `an open spot next to a blocked one is still found`() {
        // A block sits over the slab at 0,64,0 with one open block between; the floor around it is open.
        val world = world { x, y, z -> y <= 63 || (x == 0 && z == 0 && (y == 64 || y == 66)) }
        assertSpot(0.5, 65.0, -0.5, PoseListenerCleanup.findSafeLocation(Location(world, 0.5, 64.6, 0.5)))
    }

    @Test
    fun `standing up goes back to where the player sat down, facing the way they look now`() {
        val world = world { _, y, _ -> y <= 63 || y == 65 }
        val found = PoseListenerCleanup.standUpSpot(
            Location(world, 0.3, 64.1, 0.4, 90f, 10f), Location(world, 0.3, 64.0, 0.4, 0f, 0f)
        )
        assertEquals(Location(world, 0.3, 64.0, 0.4, 90f, 10f), found)
    }

    @Test
    fun `a spot that has been blocked since is not used`() {
        val world = world { x, y, z -> y <= 63 || (x == 0 && y == 64 && z == 0) }
        `when`(world.hasCollisionsIn(any(BoundingBox::class.java))).thenReturn(true)
        assertSpot(0.5, 65.0, 0.5, PoseListenerCleanup.standUpSpot(Location(world, 0.5, 64.1, 0.5), Location(world, 0.5, 64.0, 0.5)))
    }

    @Test
    fun `a player who has been moved away is not pulled back`() {
        val world = world { _, y, _ -> y <= 63 }
        assertSpot(9.5, 64.0, 0.5, PoseListenerCleanup.standUpSpot(Location(world, 9.5, 64.0, 0.5), Location(world, 0.5, 64.0, 0.5)))
    }
}
