package com.iceboatbot;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;

/** Skanuje bloki wokół łódki i oznacza, gdzie jest lód z wolną przestrzenią nad nim. */
public final class TrackScanner {
	public static final int RADIUS = 72;

	private TrackScanner() {
	}

	public static boolean isIce(BlockState s) {
		return s.isOf(Blocks.ICE) || s.isOf(Blocks.PACKED_ICE) || s.isOf(Blocks.BLUE_ICE) || s.isOf(Blocks.FROSTED_ICE);
	}

	/** Czy pod łódką (na wysokości floorY) jest lód? Zwraca poprawną wysokość lub Integer.MIN_VALUE. */
	public static int findFloorY(ClientWorld world, double x, double y, double z) {
		int bx = (int) Math.floor(x);
		int bz = (int) Math.floor(z);
		int base = (int) Math.floor(y + 0.1) - 1;
		BlockPos.Mutable p = new BlockPos.Mutable();
		for (int dy : new int[] {0, -1, 1}) {
			p.set(bx, base + dy, bz);
			if (isIce(world.getBlockState(p))) {
				return base + dy;
			}
		}
		return Integer.MIN_VALUE;
	}

	public static Grid scan(ClientWorld world, int cx, int cz, int floorY, TrackMemory memory) {
		int size = RADIUS * 2 + 1;
		int ox = cx - RADIUS;
		int oz = cz - RADIUS;
		Grid grid = new Grid(ox, oz, size);

		int chunkMinX = ox >> 4;
		int chunkMinZ = oz >> 4;
		int chunksW = ((ox + size - 1) >> 4) - chunkMinX + 1;
		int chunksH = ((oz + size - 1) >> 4) - chunkMinZ + 1;
		boolean[] loaded = new boolean[chunksW * chunksH];
		for (int a = 0; a < chunksW; a++) {
			for (int b = 0; b < chunksH; b++) {
				loaded[b * chunksW + a] = world.isChunkLoaded(chunkMinX + a, chunkMinZ + b);
			}
		}

		BlockPos.Mutable p = new BlockPos.Mutable();
		for (int dz = 0; dz < size; dz++) {
			int z = oz + dz;
			int chunkRow = ((z >> 4) - chunkMinZ) * chunksW;
			for (int dx = 0; dx < size; dx++) {
				int x = ox + dx;
				boolean ok;
				if (loaded[chunkRow + ((x >> 4) - chunkMinX)]) {
					ok = drivable(world, p, x, floorY, z);
					if (ok) {
						memory.addDrivable(BlockPos.asLong(x, floorY, z));
					}
				} else {
					ok = memory.isDrivable(BlockPos.asLong(x, floorY, z));
				}
				grid.free[dz * size + dx] = ok;
			}
		}
		return grid;
	}

	private static boolean drivable(ClientWorld world, BlockPos.Mutable p, int x, int y, int z) {
		p.set(x, y, z);
		if (!isIce(world.getBlockState(p))) {
			return false;
		}
		p.set(x, y + 1, z);
		if (!world.getBlockState(p).getCollisionShape(world, p).isEmpty()) {
			return false;
		}
		p.set(x, y + 2, z);
		return world.getBlockState(p).getCollisionShape(world, p).isEmpty();
	}
}
