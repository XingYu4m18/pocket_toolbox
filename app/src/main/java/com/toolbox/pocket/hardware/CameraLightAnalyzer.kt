package com.toolbox.pocket.hardware

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.toolbox.pocket.core.light.ExposureMetadata
import com.toolbox.pocket.core.light.LightEstimator
import com.toolbox.pocket.core.light.LightMeasurement
import com.toolbox.pocket.core.light.MeteringMode
import java.util.concurrent.atomic.AtomicReference

data class CameraLightFrame(
    val measurement: LightMeasurement,
    val exposure: ExposureMetadata
)

@OptIn(ExperimentalCamera2Interop::class)
class CameraLightAnalyzer(
    private val meteringModeProvider: () -> MeteringMode,
    private val calibrationProvider: () -> Double,
    private val onMeasurement: (CameraLightFrame) -> Unit
) : ImageAnalysis.Analyzer {

    private val latestExposure = AtomicReference(ExposureMetadata())
    @Volatile
    private var defaultLensAperture: Float? = null
    @Volatile
    private var lastEmitTimeMs: Long = 0L

    private var yBuffer = ByteArray(0)

    val captureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            val expNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME)
            val iso = result.get(CaptureResult.SENSOR_SENSITIVITY)
            val aperture = result.get(CaptureResult.LENS_APERTURE) ?: defaultLensAperture
            latestExposure.set(
                ExposureMetadata(
                    exposureTimeNs = expNs,
                    iso = iso,
                    aperture = aperture,
                    timestampNs = System.nanoTime()
                )
            )
        }
    }

    fun attachCameraInfo(camera: Camera) {
        try {
            val info = Camera2CameraInfo.from(camera.cameraInfo)
            val apertures = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
            defaultLensAperture = apertures?.firstOrNull()
        } catch (_: Throwable) {
            defaultLensAperture = null
        }
    }

    fun attachToBuilder(builder: ImageAnalysis.Builder) {
        Camera2Interop.Extender(builder)
            .setSessionCaptureCallback(captureCallback)
    }

    override fun analyze(image: ImageProxy) {
        try {
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastEmitTimeMs < 90L) return

            val yPlane = image.planes.firstOrNull() ?: return
            val buffer = yPlane.buffer
            val size = buffer.remaining()
            if (size <= 0) return

            if (yBuffer.size < size) {
                yBuffer = ByteArray(size)
            }
            buffer.rewind()
            buffer.get(yBuffer, 0, size)

            val meanLuma = LightEstimator.computeSampledLuma(
                yPlane = yBuffer,
                width = image.width,
                height = image.height,
                rowStride = yPlane.rowStride,
                pixelStride = yPlane.pixelStride,
                mode = meteringModeProvider(),
                step = 4
            )

            val exposure = latestExposure.get()
            val measurement = LightEstimator.estimateLux(
                meanLuma255 = meanLuma,
                exposure = exposure,
                calibrationFactor = calibrationProvider()
            )
            lastEmitTimeMs = nowMs
            onMeasurement(CameraLightFrame(measurement = measurement, exposure = exposure))
        } finally {
            image.close()
        }
    }
}
