package com.iceboatbot;

import net.minecraft.util.math.MathHelper;

/** Lokalna mapa "tu da się jechać" wokół łódki (1 komórka = 1 blok, widok z góry). */
public final class Grid {
	public final int ox, oz, size;
	public final boolean[] free;

	public Grid(int ox, int oz, int size) {
		this.ox = ox;
		this.oz = oz;
		this.size = size;
		this.free = new boolean[size * size];
	}

	public boolean isFree(double x, double z) {
		int ix = MathHelper.floor(x) - ox;
		int iz = MathHelper.floor(z) - oz;
		if (ix < 0 || iz < 0 || ix >= size || iz >= size) {
			return false;
		}
		return free[iz * size + ix];
	}
}
