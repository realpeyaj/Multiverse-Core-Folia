package org.mvplugins.multiverse.core.utils.compatibility

import org.mvplugins.multiverse.core.TestWithMockBukkit
import org.mvplugins.multiverse.core.utils.compatibility.FoliaCompatibility.WorldUnloadOutcome
import org.mvplugins.multiverse.core.world.MultiverseWorld
import org.mvplugins.multiverse.core.world.WorldManager
import org.mvplugins.multiverse.core.world.options.CloneWorldOptions
import org.mvplugins.multiverse.core.world.options.CreateWorldOptions
import org.mvplugins.multiverse.core.world.options.DeleteWorldOptions
import org.mvplugins.multiverse.core.world.options.LoadWorldOptions
import org.mvplugins.multiverse.core.world.options.RegenWorldOptions
import org.mvplugins.multiverse.core.world.options.RemoveWorldOptions
import org.mvplugins.multiverse.core.world.options.UnloadWorldOptions
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FoliaCompatibilityTest : TestWithMockBukkit() {

    @Test
    fun `Non-Folia server detection defaults cleanly`() {
        assertFalse(FoliaCompatibility.isFolia())
        assertFalse(FoliaCompatibility.hasCanvasAsyncWorldUnload())
        assertTrue(FoliaCompatibility.isGlobalTickThread())

        val world = server.addSimpleWorld("world")
        assertTrue(FoliaCompatibility.isOwnedByCurrentRegion(world.spawnLocation))
        assertTrue(FoliaCompatibility.isOwnedByCurrentRegion(world, 0, 0))
    }

    @Test
    fun `WorldUnloadOutcome maps all Canvas enum names`() {
        assertEquals(WorldUnloadOutcome.SUCCESS, WorldUnloadOutcome.fromCanvasResult("SUCCESS"))
        assertTrue(WorldUnloadOutcome.SUCCESS.isSuccess)
        assertEquals(WorldUnloadOutcome.PLAYERS_PRESENT, WorldUnloadOutcome.fromCanvasResult("FAIL_PLAYERS_PRESENT"))
        assertEquals(WorldUnloadOutcome.PLAYERS_JOINING, WorldUnloadOutcome.fromCanvasResult("FAIL_PLAYERS_JOINING"))
        assertEquals(WorldUnloadOutcome.ALREADY_UNLOADING, WorldUnloadOutcome.fromCanvasResult("FAIL_ALREADY_UNLOADING"))
        assertEquals(WorldUnloadOutcome.IS_OVERWORLD, WorldUnloadOutcome.fromCanvasResult("FAIL_IS_OVERWORLD"))
        assertEquals(WorldUnloadOutcome.UNLOAD_EVENT_CANCELLED, WorldUnloadOutcome.fromCanvasResult("FAIL_UNLOAD_EVENT"))
        assertEquals(WorldUnloadOutcome.IS_SHUTDOWN, WorldUnloadOutcome.fromCanvasResult("FAIL_IS_SHUTDOWN"))
        assertEquals(WorldUnloadOutcome.UNKNOWN, WorldUnloadOutcome.fromCanvasResult("FAIL_UNKNOWN"))
        assertEquals(WorldUnloadOutcome.UNKNOWN, WorldUnloadOutcome.fromCanvasResult(null))
        assertFalse(WorldUnloadOutcome.UNKNOWN.isSuccess)
    }

    @Test
    fun `Scheduler helpers execute on non-Folia server`() {
        val globalRan = AtomicBoolean(false)
        FoliaCompatibility.runGlobal(multiverseCore) { globalRan.set(true) }
        assertTrue(globalRan.get())

        val locRan = AtomicBoolean(false)
        val spawn = server.addSimpleWorld("world").spawnLocation
        FoliaCompatibility.runAtLocationNowOrSchedule(multiverseCore, spawn) { locRan.set(true) }
        assertTrue(locRan.get())

        val delayedRan = AtomicBoolean(false)
        val handle = FoliaCompatibility.runGlobalLater(multiverseCore, { delayedRan.set(true) }, 5L)
        handle.cancel()
        server.scheduler.performTicks(10L)
        assertFalse(delayedRan.get())
    }

    @Test
    fun `Async world lifecycle operations work end-to-end`() {
        val worldManager = serviceLocator.getActiveService(WorldManager::class.java)!!

        val created = worldManager.createWorldAsync(CreateWorldOptions.worldName("async_world")).toAttempt()
        assertTrue(created.isSuccess)

        val unloaded = worldManager.unloadWorldAsync(UnloadWorldOptions.world(created.get())).toAttempt()
        assertTrue(unloaded.isSuccess)
        assertTrue(worldManager.isUnloadedWorld("async_world"))

        val reloaded = worldManager.loadWorldAsync(LoadWorldOptions.world(unloaded.get())).toAttempt()
        assertTrue(reloaded.isSuccess)
        assertTrue(worldManager.isLoadedWorld("async_world"))

        val cloned = worldManager.cloneWorldAsync(
            CloneWorldOptions.fromTo(reloaded.get() as MultiverseWorld, "async_clone")
        ).toAttempt()
        assertTrue(cloned.isSuccess)

        val removed = worldManager.removeWorldAsync(RemoveWorldOptions.world(cloned.get())).toAttempt()
        assertTrue(removed.isSuccess)
        assertFalse(worldManager.isWorld("async_clone"))

        val regened = worldManager.regenWorldAsync(RegenWorldOptions.world(reloaded.get())).toAttempt()
        assertTrue(regened.isSuccess)

        val deleted = worldManager.deleteWorldAsync(DeleteWorldOptions.world(regened.get())).toAttempt()
        assertTrue(deleted.isSuccess)
        assertFalse(worldManager.isWorld("async_world"))
    }
}
