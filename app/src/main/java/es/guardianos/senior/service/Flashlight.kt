package es.guardianos.senior.service

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager

/**
 * Linterna sin abrir la camara: un solo boton grande enciende y apaga. Se usa el flash trasero y,
 * si el movil no tiene, el boton se esconde en vez de fallar.
 */
object Flashlight {

    @Volatile
    private var on = false

    fun isOn(): Boolean = on

    fun isAvailable(context: Context): Boolean = torchCameraId(context) != null

    fun toggle(context: Context): Boolean = set(context, !on)

    fun set(context: Context, enable: Boolean): Boolean {
        val cameraId = torchCameraId(context) ?: return false
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
        val result = runCatching { manager.setTorchMode(cameraId, enable) }.isSuccess
        if (result) on = enable
        return result
    }

    private fun torchCameraId(context: Context): String? {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null
        return runCatching {
            manager.cameraIdList.firstOrNull { id ->
                val characteristics = manager.getCameraCharacteristics(id)
                characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    characteristics.get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
            }
        }.getOrNull()
    }
}
