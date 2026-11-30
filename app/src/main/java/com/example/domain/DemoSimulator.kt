package com.example.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sin

enum class DemoScenario(val label: String, val description: String) {
    HEARTBEAT_ABNORMALITY(
        "Heartbeat Abnormality",
        "Simulates acute tachycardia (168 BPM) and ventricular arrhythmia waveform."
    ),
    CRITICAL_LOW_GLUCOSE(
        "Critical Low Glucose",
        "Simulates acute hypoglycemia dropping to 42 mg/dL (below safe 70 mg/dL threshold)."
    ),
    GLUCOSE_DROPPING_ZERO(
        "Glucose Level Drops to 0",
        "Simulates severe sudden metabolic shock dropping glucose reading to 0 mg/dL."
    ),
    CRITICAL_LOW_BATTERY(
        "Patch Low Battery (< 10%)",
        "Simulates patch charge dropping to 8%, activating urgent low-battery warning and phone alert."
    )
}

data class DemoState(
    val isActive: Boolean = false,
    val scenario: DemoScenario = DemoScenario.HEARTBEAT_ABNORMALITY,
    val simulatedBpm: Int? = 168,
    val simulatedGlucose: Float? = 42f,
    val simulatedBattery: Float? = null,
    val simulatedPpgWaveform: List<Float> = emptyList(),
    val simulatedGlucoseWaveform: List<Float> = emptyList()
)

class DemoSimulator(
    private val scope: CoroutineScope,
    private val emergencyManager: EmergencyManager
) {
    private val _demoState = MutableStateFlow(DemoState())
    val demoState: StateFlow<DemoState> = _demoState.asStateFlow()

    private var simulationJob: Job? = null

    fun startDemo(scenario: DemoScenario) {
        simulationJob?.cancel()

        val initialBpm = when (scenario) {
            DemoScenario.HEARTBEAT_ABNORMALITY -> 168
            else -> 74
        }
        val initialGlucose = when (scenario) {
            DemoScenario.HEARTBEAT_ABNORMALITY -> 98f
            DemoScenario.CRITICAL_LOW_GLUCOSE -> 42f
            DemoScenario.GLUCOSE_DROPPING_ZERO -> 0.0f
            DemoScenario.CRITICAL_LOW_BATTERY -> 105f
        }
        val initialBattery = when (scenario) {
            DemoScenario.CRITICAL_LOW_BATTERY -> 8.0f
            else -> 85.0f
        }

        _demoState.value = DemoState(
            isActive = true,
            scenario = scenario,
            simulatedBpm = initialBpm,
            simulatedGlucose = initialGlucose,
            simulatedBattery = initialBattery
        )

        // Trigger the emergency response flow
        val alertReason = when (scenario) {
            DemoScenario.HEARTBEAT_ABNORMALITY -> "ACUTE TACHYCARDIA DETECTED: Heart rate 168 BPM exceeding safety limits!"
            DemoScenario.CRITICAL_LOW_GLUCOSE -> "CRITICAL HYPOGLYCEMIA: Glucose at 42 mg/dL below safe threshold!"
            DemoScenario.GLUCOSE_DROPPING_ZERO -> "EXTREME EMERGENCY: Glucose reading dropped to 0 mg/dL!"
            DemoScenario.CRITICAL_LOW_BATTERY -> "CRITICAL LOW BATTERY: Patch charge is at 8% (< 10%). Charge immediately!"
        }
        emergencyManager.triggerEmergency(alertReason, isDemo = true)

        // Run isolated waveform generation loop
        simulationJob = scope.launch(Dispatchers.Default) {
            val ppgPoints = mutableListOf<Float>()
            val gluPoints = mutableListOf<Float>()
            var tick = 0

            while (isActive && _demoState.value.isActive) {
                tick++
                // Generate abnormal or tachycardic PPG wave
                val freq = if (scenario == DemoScenario.HEARTBEAT_ABNORMALITY) 0.35f else 0.15f
                val noise = if (scenario == DemoScenario.HEARTBEAT_ABNORMALITY) ((sin(tick * 0.8) * 15f).toFloat()) else 0f
                val ppgVal = ((sin(tick * freq) * 80f + sin(tick * freq * 2) * 35f + noise)).toFloat()

                // Generate simulated glucose trend
                val gluVal = when (scenario) {
                    DemoScenario.GLUCOSE_DROPPING_ZERO -> {
                        val drop = (100f - tick * 1.5f).coerceAtLeast(0f)
                        drop
                    }
                    DemoScenario.CRITICAL_LOW_GLUCOSE -> {
                        42f + (sin(tick * 0.05) * 2f).toFloat()
                    }
                    DemoScenario.HEARTBEAT_ABNORMALITY -> {
                        98f + (sin(tick * 0.03) * 4f).toFloat()
                    }
                    DemoScenario.CRITICAL_LOW_BATTERY -> {
                        105f + (sin(tick * 0.02) * 1.5f).toFloat()
                    }
                }

                ppgPoints.add(ppgVal)
                if (ppgPoints.size > 200) ppgPoints.removeAt(0)

                gluPoints.add(gluVal)
                if (gluPoints.size > 200) gluPoints.removeAt(0)

                val displayBpm = if (scenario == DemoScenario.HEARTBEAT_ABNORMALITY) (165 + (tick % 7)) else 74
                val displayGlucose = gluVal

                _demoState.value = _demoState.value.copy(
                    simulatedBpm = displayBpm,
                    simulatedGlucose = displayGlucose,
                    simulatedPpgWaveform = ppgPoints.toList(),
                    simulatedGlucoseWaveform = gluPoints.toList()
                )

                delay(50L)
            }
        }
    }

    fun stopDemo() {
        simulationJob?.cancel()
        emergencyManager.cancelEmergency()
        _demoState.value = DemoState(isActive = false)
    }
}
