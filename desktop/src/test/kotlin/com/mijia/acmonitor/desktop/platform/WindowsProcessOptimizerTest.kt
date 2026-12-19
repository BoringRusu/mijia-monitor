package com.mijia.acmonitor.desktop.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class WindowsProcessOptimizerTest {

    @Test
    fun setEfficiencyMode_togglesEcoQosAndPriorityAndRestoresCleanly() {
        assumeTrue(WindowsProcessOptimizer.isWindows())
        try {
            val enabled = WindowsProcessOptimizer.setEfficiencyMode(true)
            assertTrue("Expected Windows support", enabled.supported)
            assertTrue("Expected EcoQoS applied: ${enabled.errorMessage}", enabled.ecoQosApplied)
            assertTrue("Expected priority applied: ${enabled.errorMessage}", enabled.priorityApplied)
            assertTrue("Expected active=true", enabled.active)

            val activeState = WindowsProcessOptimizer.queryCurrentProcessState()
            assertNotNull("Expected NtQueryInformationProcess(77) result", activeState)
            assertEquals("Expected IDLE_PRIORITY_CLASS", IDLE_PRIORITY_CLASS, activeState!!.priorityClass)
            assertTrue(
                "Expected EXECUTION_SPEED bit in ControlMask (was ${activeState.controlMask})",
                (activeState.controlMask and PROCESS_POWER_THROTTLING_EXECUTION_SPEED) != 0,
            )
            assertTrue(
                "Expected EXECUTION_SPEED bit in StateMask (was ${activeState.stateMask})",
                (activeState.stateMask and PROCESS_POWER_THROTTLING_EXECUTION_SPEED) != 0,
            )

            val trimmed = WindowsProcessOptimizer.trimWorkingSet(triggerGc = false)
            assertTrue("Expected trimWorkingSet to succeed", trimmed)
        } finally {
            val restored = WindowsProcessOptimizer.setEfficiencyMode(false)
            assertTrue("Expected Windows support on restore", restored.supported)
            assertFalse("Expected active=false after restore", restored.active)
            assertTrue("Expected priority restored: ${restored.errorMessage}", restored.priorityApplied)
            assertEquals(false, restored.active)

            val restoredState = WindowsProcessOptimizer.queryCurrentProcessState()
            assertNotNull("Expected NtQueryInformationProcess(77) result after restore", restoredState)
            assertEquals("Expected NORMAL_PRIORITY_CLASS after restore", NORMAL_PRIORITY_CLASS, restoredState!!.priorityClass)
            assertEquals(
                "Expected EXECUTION_SPEED cleared in StateMask (was ${restoredState.stateMask})",
                0,
                restoredState.stateMask and PROCESS_POWER_THROTTLING_EXECUTION_SPEED,
            )
        }
    }
}
