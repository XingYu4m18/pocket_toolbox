package com.toolbox.pocket.hardware

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class SensorCapabilityItem(
    val name: String,
    val available: Boolean,
    val detail: String
)

data class DeviceCapabilities(
    val hasAnyCamera: Boolean,
    val hasFrontCamera: Boolean,
    val hasMicrophone: Boolean,
    val hasLightSensor: Boolean,
    val hasAmbientTempSensor: Boolean,
    val hasHumiditySensor: Boolean,
    val hasPressureSensor: Boolean,
    val items: List<SensorCapabilityItem>
)

object DeviceSensorProbe {

    fun inspect(context: Context): DeviceCapabilities {
        val pm = context.packageManager
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

        val hasAnyCamera = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        val hasFrontCamera = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT)
        val hasMicrophone = pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)

        val lightSensor = sm?.getDefaultSensor(Sensor.TYPE_LIGHT)
        val tempSensor = sm?.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE)
        val humiditySensor = sm?.getDefaultSensor(Sensor.TYPE_RELATIVE_HUMIDITY)
        val pressureSensor = sm?.getDefaultSensor(Sensor.TYPE_PRESSURE)

        val items = listOf(
            SensorCapabilityItem(
                name = "摄像头模组",
                available = hasAnyCamera,
                detail = if (hasFrontCamera) "后置 + 前置可用（支持光强检测）" else if (hasAnyCamera) "单摄像头可用" else "未检测到摄像头"
            ),
            SensorCapabilityItem(
                name = "麦克风输入",
                available = hasMicrophone,
                detail = if (hasMicrophone) "PCM 音频采集可用（支持分贝检测）" else "未检测到麦克风"
            ),
            SensorCapabilityItem(
                name = "环境光传感器",
                available = lightSensor != null,
                detail = lightSensor?.name ?: "未配备独立光感，将由摄像头测光"
            ),
            SensorCapabilityItem(
                name = "环境温度传感器",
                available = tempSensor != null,
                detail = tempSensor?.name ?: "主流手机无内置，可手动输入环境温度"
            ),
            SensorCapabilityItem(
                name = "相对湿度传感器",
                available = humiditySensor != null,
                detail = humiditySensor?.name ?: "主流手机无内置，可手动输入相对湿度"
            ),
            SensorCapabilityItem(
                name = "气压传感器",
                available = pressureSensor != null,
                detail = pressureSensor?.name ?: "未配备"
            )
        )

        return DeviceCapabilities(
            hasAnyCamera = hasAnyCamera,
            hasFrontCamera = hasFrontCamera,
            hasMicrophone = hasMicrophone,
            hasLightSensor = lightSensor != null,
            hasAmbientTempSensor = tempSensor != null,
            hasHumiditySensor = humiditySensor != null,
            hasPressureSensor = pressureSensor != null,
            items = items
        )
    }

    fun observeSensor(context: Context, sensorType: Int): Flow<Float> = callbackFlow {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(sensorType)
        if (sm == null || sensor == null) {
            close()
            return@callbackFlow
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.isNotEmpty()) {
                    trySend(event.values[0])
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose {
            sm.unregisterListener(listener)
        }
    }
}
