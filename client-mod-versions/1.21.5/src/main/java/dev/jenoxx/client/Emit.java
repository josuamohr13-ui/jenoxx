package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Viele Ecken schnell schreiben: Matrix nur einmal auslesen und jede Ecke in einem Rutsch abgeben (wie Minecraft bei Figuren). */
final class Emit {
	private final VertexConsumer to;
	private final float a00, a10, a20, a30, a01, a11, a21, a31, a02, a12, a22, a32;
	private final float n00, n10, n20, n01, n11, n21, n02, n12, n22;

	Emit(VertexConsumer to, PoseStack.Pose p) {
		this.to = to;
		var m = p.pose();
		a00 = m.m00();
		a10 = m.m10();
		a20 = m.m20();
		a30 = m.m30();
		a01 = m.m01();
		a11 = m.m11();
		a21 = m.m21();
		a31 = m.m31();
		a02 = m.m02();
		a12 = m.m12();
		a22 = m.m22();
		a32 = m.m32();
		var n = p.normal();
		n00 = n.m00();
		n10 = n.m10();
		n20 = n.m20();
		n01 = n.m01();
		n11 = n.m11();
		n21 = n.m21();
		n02 = n.m02();
		n12 = n.m12();
		n22 = n.m22();
	}

	private float fx, fy, fz;

	/** Normale fuer die naechsten Ecken: bei einer ebenen Flaeche reicht einmal rechnen. */
	void face(float nx, float ny, float nz) {
		fx = n00 * nx + n10 * ny + n20 * nz;
		fy = n01 * nx + n11 * ny + n21 * nz;
		fz = n02 * nx + n12 * ny + n22 * nz;
		float l = fx * fx + fy * fy + fz * fz;
		if (l > 1e-8f && Math.abs(l - 1) > 1e-3f) {
			l = 1 / (float) Math.sqrt(l);
			fx *= l;
			fy *= l;
			fz *= l;
		}
	}

	void at(float x, float y, float z, int argb, float u, float v, int overlay, int light) {
		to.addVertex(a00 * x + a10 * y + a20 * z + a30, a01 * x + a11 * y + a21 * z + a31, a02 * x + a12 * y + a22 * z + a32,
				argb, u, v, overlay, light, fx, fy, fz);
	}

	void put(float x, float y, float z, int argb, float u, float v, int overlay, int light, float nx, float ny, float nz) {
		float ax = n00 * nx + n10 * ny + n20 * nz, ay = n01 * nx + n11 * ny + n21 * nz, az = n02 * nx + n12 * ny + n22 * nz;
		float l = ax * ax + ay * ay + az * az;
		if (l > 1e-8f && Math.abs(l - 1) > 1e-3f) {
			l = 1 / (float) Math.sqrt(l);
			ax *= l;
			ay *= l;
			az *= l;
		}
		to.addVertex(a00 * x + a10 * y + a20 * z + a30, a01 * x + a11 * y + a21 * z + a31, a02 * x + a12 * y + a22 * z + a32,
				argb, u, v, overlay, light, ax, ay, az);
	}
}
