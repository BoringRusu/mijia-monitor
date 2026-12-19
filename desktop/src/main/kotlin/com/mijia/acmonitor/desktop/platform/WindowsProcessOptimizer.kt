package com.mijia.acmonitor.desktop.platform

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import java.util.Locale

data class EfficiencyModeResult(
    val supported: Boolean,
    val active: Boolean,
    val ecoQosApplied: Boolean,
    val priorityApplied: Boolean,
    val timerResolutionIgnored: Boolean = false,
    val errorMessage: String? = null,
)

internal data class ProcessEfficiencyDiagnostics(
    val priorityClass: Int,
    val controlMask: Int,
    val stateMask: Int,
)

@Structure.FieldOrder("Version", "ControlMask", "StateMask")
internal class ProcessPowerThrottlingState : Structure() {
    @JvmField var Version: Int = PROCESS_POWER_THROTTLING_CURRENT_VERSION
    @JvmField var ControlMask: Int = 0
    @JvmField var StateMask: Int = 0
}

private interface Kernel32Ext : StdCallLibrary {
    fun GetCurrentProcess(): Pointer

    fun GetPriorityClass(hProcess: Pointer): Int

    fun SetPriorityClass(
        hProcess: Pointer,
        dwPriorityClass: Int,
    ): Boolean

    fun SetProcessInformation(
        hProcess: Pointer,
        processInformationClass: Int,
        processInformation: Structure,
        processInformationSize: Int,
    ): Boolean

    fun OpenProcess(
        dwDesiredAccess: Int,
        bInheritHandle: Boolean,
        dwProcessId: Int,
    ): Pointer?

    fun CloseHandle(hObject: Pointer): Boolean

    fun K32EmptyWorkingSet(hProcess: Pointer): Boolean

    fun GetLastError(): Int
}

private interface NtdllExt : StdCallLibrary {
    fun NtQueryInformationProcess(
        hProcess: Pointer,
        processInformationClass: Int,
        processInformation: Structure,
        processInformationLength: Int,
        returnLength: IntByReference?,
    ): Int
}

internal const val PROCESS_INFORMATION_CLASS_POWER_THROTTLING = 4
internal const val NT_PROCESS_POWER_THROTTLING_STATE = 77
internal const val PROCESS_SET_INFORMATION = 0x0200
internal const val PROCESS_POWER_THROTTLING_CURRENT_VERSION = 1
internal const val PROCESS_POWER_THROTTLING_EXECUTION_SPEED = 0x1
internal const val PROCESS_POWER_THROTTLING_IGNORE_TIMER_RESOLUTION = 0x4
internal const val IDLE_PRIORITY_CLASS = 0x00000040
internal const val NORMAL_PRIORITY_CLASS = 0x00000020

/**
 * Safe Windows-only wrapper for Efficiency Mode (EcoQoS + IDLE_PRIORITY_CLASS)
 * and working-set trimming via `kernel32.dll`.
 */
object WindowsProcessOptimizer {

    private val kernel32: Kernel32Ext? by lazy {
        if (!isWindows()) return@lazy null
        runCatching {
            Native.load("kernel32", Kernel32Ext::class.java)
        }.getOrNull()
    }

    private val ntdll: NtdllExt? by lazy {
        if (!isWindows()) return@lazy null
        runCatching {
            Native.load("ntdll", NtdllExt::class.java)
        }.getOrNull()
    }

    fun isWindows(): Boolean {
        val osName = System.getProperty("os.name").orEmpty().lowercase(Locale.US)
        return osName.contains("win")
    }

    private data class HandleApplyResult(
        val ecoQosApplied: Boolean,
        val priorityApplied: Boolean,
        val timerResolutionIgnored: Boolean,
        val errors: List<String>,
    )

    private fun applyThrottlingToHandle(
        lib: Kernel32Ext,
        hProcess: Pointer,
        enabled: Boolean,
    ): HandleApplyResult {
        val errors = mutableListOf<String>()
        val ecoQosApplied: Boolean
        val priorityApplied: Boolean
        val timerResolutionIgnored: Boolean

        val combinedMask = PROCESS_POWER_THROTTLING_EXECUTION_SPEED or
            PROCESS_POWER_THROTTLING_IGNORE_TIMER_RESOLUTION
        val combinedState = ProcessPowerThrottlingState().apply {
            Version = PROCESS_POWER_THROTTLING_CURRENT_VERSION
            ControlMask = combinedMask
            StateMask = if (enabled) combinedMask else 0
        }

        if (enabled) {
            // Single combined call so IGNORE_TIMER_RESOLUTION (0x4) does not overwrite EXECUTION_SPEED (0x1).
            val combinedOk = lib.SetProcessInformation(
                hProcess,
                PROCESS_INFORMATION_CLASS_POWER_THROTTLING,
                combinedState,
                combinedState.size(),
            )
            if (combinedOk) {
                ecoQosApplied = true
                timerResolutionIgnored = true
            } else {
                // Fallback for older Windows 10 builds that reject 0x4.
                val ecoOnly = ProcessPowerThrottlingState().apply {
                    Version = PROCESS_POWER_THROTTLING_CURRENT_VERSION
                    ControlMask = PROCESS_POWER_THROTTLING_EXECUTION_SPEED
                    StateMask = PROCESS_POWER_THROTTLING_EXECUTION_SPEED
                }
                ecoQosApplied = lib.SetProcessInformation(
                    hProcess,
                    PROCESS_INFORMATION_CLASS_POWER_THROTTLING,
                    ecoOnly,
                    ecoOnly.size(),
                )
                timerResolutionIgnored = false
                if (!ecoQosApplied) {
                    errors.add("EcoQoS(err=${lib.GetLastError()})")
                }
            }

            priorityApplied = lib.SetPriorityClass(hProcess, IDLE_PRIORITY_CLASS)
            if (!priorityApplied) {
                errors.add("Priority(err=${lib.GetLastError()})")
            }
        } else {
            priorityApplied = lib.SetPriorityClass(hProcess, NORMAL_PRIORITY_CLASS)
            if (!priorityApplied) {
                errors.add("Priority(err=${lib.GetLastError()})")
            }

            val combinedOk = lib.SetProcessInformation(
                hProcess,
                PROCESS_INFORMATION_CLASS_POWER_THROTTLING,
                combinedState,
                combinedState.size(),
            )
            if (combinedOk) {
                ecoQosApplied = true
                timerResolutionIgnored = true
            } else {
                val ecoOnly = ProcessPowerThrottlingState().apply {
                    Version = PROCESS_POWER_THROTTLING_CURRENT_VERSION
                    ControlMask = PROCESS_POWER_THROTTLING_EXECUTION_SPEED
                    StateMask = 0
                }
                ecoQosApplied = lib.SetProcessInformation(
                    hProcess,
                    PROCESS_INFORMATION_CLASS_POWER_THROTTLING,
                    ecoOnly,
                    ecoOnly.size(),
                )
                timerResolutionIgnored = false
                if (!ecoQosApplied) {
                    errors.add("EcoQoS(err=${lib.GetLastError()})")
                }
            }
        }

        return HandleApplyResult(
            ecoQosApplied = ecoQosApplied,
            priorityApplied = priorityApplied,
            timerResolutionIgnored = timerResolutionIgnored,
            errors = errors,
        )
    }

    private fun applyToSameExeParentLauncher(lib: Kernel32Ext, enabled: Boolean) {
        runCatching {
            val current = ProcessHandle.current()
            val currentCmd = current.info().command().orElse(null) ?: return
            val parent = current.parent().orElse(null) ?: return
            val parentCmd = parent.info().command().orElse(null) ?: return

            val currentLower = currentCmd.lowercase(Locale.US)
            val parentLower = parentCmd.lowercase(Locale.US)
            if (currentLower != parentLower) return
            if (!currentLower.endsWith(".exe")) return
            if (currentLower.endsWith("\\java.exe") || currentLower.endsWith("\\javaw.exe")) return

            val parentHandle = lib.OpenProcess(PROCESS_SET_INFORMATION, false, parent.pid().toInt()) ?: return
            try {
                applyThrottlingToHandle(lib, parentHandle, enabled)
            } finally {
                lib.CloseHandle(parentHandle)
            }
        }
    }

    fun setEfficiencyMode(enabled: Boolean): EfficiencyModeResult {
        if (!isWindows()) {
            return EfficiencyModeResult(
                supported = false,
                active = false,
                ecoQosApplied = false,
                priorityApplied = false,
            )
        }
        val lib = kernel32 ?: return EfficiencyModeResult(
            supported = false,
            active = false,
            ecoQosApplied = false,
            priorityApplied = false,
            errorMessage = "无法加载 kernel32",
        )

        return runCatching {
            val res = applyThrottlingToHandle(lib, lib.GetCurrentProcess(), enabled)
            applyToSameExeParentLauncher(lib, enabled)

            EfficiencyModeResult(
                supported = true,
                active = enabled && (res.ecoQosApplied || res.priorityApplied),
                ecoQosApplied = res.ecoQosApplied,
                priorityApplied = res.priorityApplied,
                timerResolutionIgnored = res.timerResolutionIgnored,
                errorMessage = res.errors.takeIf { it.isNotEmpty() }?.joinToString("; "),
            )
        }.getOrElse { err ->
            EfficiencyModeResult(
                supported = false,
                active = false,
                ecoQosApplied = false,
                priorityApplied = false,
                errorMessage = err.message,
            )
        }
    }

    internal fun queryCurrentProcessState(): ProcessEfficiencyDiagnostics? {
        if (!isWindows()) return null
        val lib = kernel32 ?: return null
        val nt = ntdll ?: return null
        return runCatching {
            val hProcess = lib.GetCurrentProcess()
            val priorityClass = lib.GetPriorityClass(hProcess)
            val state = ProcessPowerThrottlingState()
            val returnLen = IntByReference()
            val status = nt.NtQueryInformationProcess(
                hProcess,
                NT_PROCESS_POWER_THROTTLING_STATE,
                state,
                state.size(),
                returnLen,
            )
            if (status != 0) return@runCatching null
            ProcessEfficiencyDiagnostics(
                priorityClass = priorityClass,
                controlMask = state.ControlMask,
                stateMask = state.StateMask,
            )
        }.getOrNull()
    }

    fun trimWorkingSet(triggerGc: Boolean = true): Boolean {
        if (!isWindows()) return false
        val lib = kernel32 ?: return false
        if (triggerGc) {
            System.gc()
        }
        return runCatching {
            lib.K32EmptyWorkingSet(lib.GetCurrentProcess())
        }.getOrDefault(false)
    }
}
