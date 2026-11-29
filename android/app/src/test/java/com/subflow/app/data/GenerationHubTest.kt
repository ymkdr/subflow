package com.subflow.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GenerationHubTest {

    @Test
    fun backSuppressesAutoOpenUntilNewGeneration() {
        GenerationHub.onNewGenerationStarted()
        assertTrue(GenerationHub.autoOpenRunning.value)

        GenerationHub.onUserLeftRunningScreen()
        assertFalse(GenerationHub.autoOpenRunning.value)

        // Selecting another video or resuming must bring the progress screen back.
        GenerationHub.onNewGenerationStarted()
        assertTrue(GenerationHub.autoOpenRunning.value)
    }

    @Test
    fun notificationTapReopensProgress() {
        GenerationHub.onUserLeftRunningScreen()
        assertFalse(GenerationHub.autoOpenRunning.value)

        GenerationHub.onUserRequestedRunningScreen()
        assertTrue(GenerationHub.autoOpenRunning.value)
    }
}