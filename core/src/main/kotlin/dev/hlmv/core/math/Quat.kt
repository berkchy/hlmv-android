package dev.hlmv.core.math

import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

data class Quat(val x: Float, val y: Float, val z: Float, val w: Float) {
    fun normalized(): Quat {
        val len = kotlin.math.sqrt(x * x + y * y + z * z + w * w)
        return if (len > 1e-8f) Quat(x / len, y / len, z / len, w / len) else IDENTITY
    }

    fun conjugate() = Quat(-x, -y, -z, w)

    companion object {
        val IDENTITY = Quat(0f, 0f, 0f, 1f)

        fun fromEulerRadians(rx: Float, ry: Float, rz: Float): Quat {
            val sr = sin(rx * 0.5f)
            val cr = cos(rx * 0.5f)
            val sp = sin(ry * 0.5f)
            val cp = cos(ry * 0.5f)
            val sy = sin(rz * 0.5f)
            val cy = cos(rz * 0.5f)
            return Quat(
                sr * cp * cy - cr * sp * sy,
                cr * sp * cy + sr * cp * sy,
                cr * cp * sy - sr * sp * cy,
                cr * cp * cy + sr * sp * sy
            )
        }

        fun slerp(a: Quat, b: Quat, t: Float): Quat {
            var bx = b.x
            var by = b.y
            var bz = b.z
            var bw = b.w
            var dot = a.x * bx + a.y * by + a.z * bz + a.w * bw
            if (dot < 0f) {
                bx = -bx
                by = -by
                bz = -bz
                bw = -bw
                dot = -dot
            }
            if (dot > 0.9995f) {
                val sclp = 1f - t
                return Quat(
                    sclp * a.x + t * bx,
                    sclp * a.y + t * by,
                    sclp * a.z + t * bz,
                    sclp * a.w + t * bw
                ).normalized()
            }
            val omega = acos(dot.coerceIn(-1f, 1f).toDouble())
            val sinom = sin(omega)
            if (sinom < 1e-6) return a.normalized()
            val sclp = (sin((1.0 - t) * omega) / sinom).toFloat()
            val sclq = (sin(t * omega) / sinom).toFloat()
            return Quat(
                sclp * a.x + sclq * bx,
                sclp * a.y + sclq * by,
                sclp * a.z + sclq * bz,
                sclp * a.w + sclq * bw
            ).normalized()
        }
    }
}
