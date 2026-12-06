package dev.hlmv.core.math

import kotlin.math.tan

class Mat4(val m: FloatArray = FloatArray(16)) {
    init {
        require(m.size == 16)
    }

    fun copy() = Mat4(m.copyOf())

    operator fun times(o: Mat4): Mat4 {
        val out = FloatArray(16)
        for (c in 0 until 4) {
            for (r in 0 until 4) {
                out[c * 4 + r] =
                    m[r] * o.m[c * 4] +
                    m[4 + r] * o.m[c * 4 + 1] +
                    m[8 + r] * o.m[c * 4 + 2] +
                    m[12 + r] * o.m[c * 4 + 3]
            }
        }
        return Mat4(out)
    }

    fun transformPoint(v: Vec3): Vec3 {
        val x = m[0] * v.x + m[4] * v.y + m[8] * v.z + m[12]
        val y = m[1] * v.x + m[5] * v.y + m[9] * v.z + m[13]
        val z = m[2] * v.x + m[6] * v.y + m[10] * v.z + m[14]
        val w = m[3] * v.x + m[7] * v.y + m[11] * v.z + m[15]
        return if (kotlin.math.abs(w - 1f) > 1e-6f && kotlin.math.abs(w) > 1e-8f) {
            Vec3(x / w, y / w, z / w)
        } else {
            Vec3(x, y, z)
        }
    }

    fun transformDirection(v: Vec3): Vec3 = Vec3(
        m[0] * v.x + m[4] * v.y + m[8] * v.z,
        m[1] * v.x + m[5] * v.y + m[9] * v.z,
        m[2] * v.x + m[6] * v.y + m[10] * v.z
    )

    companion object {
        fun identity() = Mat4(floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        ))

        fun basisGoldSrcToGl() = Mat4(floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 0f, -1f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f
        ))

        fun fromQuatPosition(q: Quat, p: Vec3): Mat4 {
            val xx = q.x * q.x
            val yy = q.y * q.y
            val zz = q.z * q.z
            val xy = q.x * q.y
            val xz = q.x * q.z
            val yz = q.y * q.z
            val wx = q.w * q.x
            val wy = q.w * q.y
            val wz = q.w * q.z
            return Mat4(floatArrayOf(
                1f - 2f * yy - 2f * zz, 2f * xy + 2f * wz, 2f * xz - 2f * wy, 0f,
                2f * xy - 2f * wz, 1f - 2f * xx - 2f * zz, 2f * yz + 2f * wx, 0f,
                2f * xz + 2f * wy, 2f * yz - 2f * wx, 1f - 2f * xx - 2f * yy, 0f,
                p.x, p.y, p.z, 1f
            ))
        }

        fun perspective(fovYRadians: Float, aspect: Float, near: Float, far: Float): Mat4 {
            val f = 1f / tan(fovYRadians * 0.5f)
            val out = FloatArray(16)
            out[0] = f / aspect
            out[5] = f
            out[10] = (far + near) / (near - far)
            out[11] = -1f
            out[14] = 2f * far * near / (near - far)
            return Mat4(out)
        }

        fun lookAt(eye: Vec3, center: Vec3, up: Vec3): Mat4 {
            val f = (center - eye).normalized()
            val s = f.cross(up).normalized()
            val u = s.cross(f)
            return Mat4(floatArrayOf(
                s.x, u.x, -f.x, 0f,
                s.y, u.y, -f.y, 0f,
                s.z, u.z, -f.z, 0f,
                -s.dot(eye), -u.dot(eye), f.dot(eye), 1f
            ))
        }
    }
}
