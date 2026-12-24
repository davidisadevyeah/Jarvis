package com.example.system

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import kotlin.math.atan2
import kotlin.math.sqrt

data class LiveSensorSnapshot(
    val azimuthDeg: Float? = null,
    val hasCompassSensor: Boolean = true,
    val tiltXDeg: Float = 0f,
    val tiltYDeg: Float = 0f,
    val hasAccelSensor: Boolean = true,
    val lux: Float? = null,
    val hasLightSensor: Boolean = true
)

/**
 * Citește senzori hardware reali ai telefonului (Busolă, Nivelă/Accelerometru, Lumină ambientală).
 * Folosește exclusiv DisplayManager pentru orientarea ecranului. Nu simulează niciodată date false.
 */
class DeviceSensorsMonitor(
    context: Context,
    private val onUpdate: (LiveSensorSnapshot) -> Unit
) : SensorEventListener {

    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val displayManager = appContext.getSystemService(DisplayManager::class.java)

    private val rotationSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val lightSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

    private val accelValues = FloatArray(3)
    private val magValues = FloatArray(3)
    private var hasAccelSample = false
    private var hasMagSample = false
    private val rotMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientation = FloatArray(3)

    private var snapshot = LiveSensorSnapshot(
        hasCompassSensor = rotationSensor != null || (accelSensor != null && magSensor != null),
        hasAccelSensor = accelSensor != null,
        hasLightSensor = lightSensor != null
    )

    fun start() {
        val sm = sensorManager ?: return
        onUpdate(snapshot)
        rotationSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        accelSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        if (rotationSensor == null) {
            magSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        }
        lightSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                updateAzimuthFromMatrix(rotMatrix)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                System.arraycopy(event.values, 0, accelValues, 0, 3)
                hasAccelSample = true
                val ax = accelValues[0]
                val ay = accelValues[1]
                val az = accelValues[2]
                val gNorm = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(0.001f)
                val pitchDeg = Math.toDegrees(atan2(ay.toDouble(), az.toDouble())).toFloat()
                val rollDeg = Math.toDegrees(atan2(-ax.toDouble(), sqrt((ay * ay + az * az).toDouble()))).toFloat()
                // Compensăm ușor după rotația curentă a ecranului via DisplayManager
                val rot = currentDisplayRotation()
                val (tx, ty) = when (rot) {
                    Surface.ROTATION_90 -> pitchDeg to -rollDeg
                    Surface.ROTATION_180 -> -rollDeg to -pitchDeg
                    Surface.ROTATION_270 -> -pitchDeg to rollDeg
                    else -> rollDeg to pitchDeg
                }
                snapshot = snapshot.copy(
                    tiltXDeg = if (gNorm > 1f) tx.coerceIn(-90f, 90f) else 0f,
                    tiltYDeg = if (gNorm > 1f) ty.coerceIn(-90f, 90f) else 0f
                )
                if (rotationSensor == null && hasMagSample) {
                    if (SensorManager.getRotationMatrix(rotMatrix, null, accelValues, magValues)) {
                        updateAzimuthFromMatrix(rotMatrix)
                    }
                } else {
                    onUpdate(snapshot)
                }
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                System.arraycopy(event.values, 0, magValues, 0, 3)
                hasMagSample = true
                if (rotationSensor == null && hasAccelSample) {
                    if (SensorManager.getRotationMatrix(rotMatrix, null, accelValues, magValues)) {
                        updateAzimuthFromMatrix(rotMatrix)
                    }
                }
            }
            Sensor.TYPE_LIGHT -> {
                snapshot = snapshot.copy(lux = event.values[0].coerceAtLeast(0f))
                onUpdate(snapshot)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun currentDisplayRotation(): Int =
        displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0

    private fun updateAzimuthFromMatrix(rawMatrix: FloatArray) {
        val (axisX, axisY) = when (currentDisplayRotation()) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
        SensorManager.remapCoordinateSystem(rawMatrix, axisX, axisY, remappedMatrix)
        SensorManager.getOrientation(remappedMatrix, orientation)
        val rawDeg = Math.toDegrees(orientation[0].toDouble()).toFloat()
        val normalized = ((rawDeg % 360f) + 360f) % 360f
        snapshot = snapshot.copy(azimuthDeg = normalized)
        onUpdate(snapshot)
    }

    companion object {
        fun cardinalDirectionRo(deg: Float): String = when {
            deg >= 337.5f || deg < 22.5f -> "Nord (N)"
            deg < 67.5f -> "Nord-Est (NE)"
            deg < 112.5f -> "Est (E)"
            deg < 157.5f -> "Sud-Est (SE)"
            deg < 202.5f -> "Sud (S)"
            deg < 247.5f -> "Sud-Vest (SV)"
            deg < 292.5f -> "Vest (V)"
            else -> "Nord-Vest (NV)"
        }

        fun describeLuxRo(lux: Float): String = when {
            lux < 10f -> "Întuneric total"
            lux < 60f -> "Lumină difuză"
            lux < 250f -> "Interior normal"
            lux < 800f -> "Birou luminos"
            lux < 5000f -> "Lumină naturală"
            else -> "Soare puternic"
        }
    }
}
