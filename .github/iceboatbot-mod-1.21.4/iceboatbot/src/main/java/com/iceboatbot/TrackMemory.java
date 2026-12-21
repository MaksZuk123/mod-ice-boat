package com.iceboatbot;

import it.unimi.dsi.fastutil.longs.Long2FloatMap;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.loader.api.FabricLoader;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Pamięć trasy zapisywana na dysku (osobno dla każdego świata/serwera):
 *  - komórki lodu, po których można jechać (przydaje się, gdy chunki nie są załadowane),
 *  - nauczone mnożniki prędkości dla obszarów 8x8 bloków.
 */
public final class TrackMemory {
	private static final int MAGIC = 0x1CEB0A7;
	private static final int MAX_CELLS = 600_000;
	public static final float MIN_FACTOR = 0.35f;
	public static final float MAX_FACTOR = 1.0f;

	private final Path file;
	private final LongOpenHashSet cells = new LongOpenHashSet();
	private final Long2FloatOpenHashMap factors = new Long2FloatOpenHashMap();
	private boolean dirty;

	public TrackMemory(String worldKey) {
		Path dir = FabricLoader.getInstance().getConfigDir().resolve("iceboatbot");
		this.file = dir.resolve(worldKey + ".bin");
		factors.defaultReturnValue(1.0f);
		load();
	}

	public boolean isDrivable(long packedPos) {
		return cells.contains(packedPos);
	}

	public void addDrivable(long packedPos) {
		if (cells.size() < MAX_CELLS && cells.add(packedPos)) {
			dirty = true;
		}
	}

	public static long regionKey(int x, int z) {
		return ((long) (x >> 3) & 0xFFFFFFFFL) | (((long) (z >> 3) & 0xFFFFFFFFL) << 32);
	}

	public float factor(int x, int z) {
		return factors.get(regionKey(x, z));
	}

	public void scaleRegion(long key, float mul) {
		float f = factors.get(key) * mul;
		f = Math.max(MIN_FACTOR, Math.min(MAX_FACTOR, f));
		factors.put(key, f);
		dirty = true;
	}

	public int cellCount() {
		return cells.size();
	}

	public void clear() {
		cells.clear();
		factors.clear();
		dirty = true;
		save();
	}

	private void load() {
		if (!Files.exists(file)) {
			return;
		}
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
			if (in.readInt() != MAGIC) {
				return;
			}
			int n = in.readInt();
			for (int i = 0; i < n; i++) {
				cells.add(in.readLong());
			}
			int m = in.readInt();
			for (int i = 0; i < m; i++) {
				long k = in.readLong();
				float v = in.readFloat();
				factors.put(k, v);
			}
		} catch (IOException e) {
			cells.clear();
			factors.clear();
		}
	}

	public void save() {
		if (!dirty) {
			return;
		}
		try {
			Files.createDirectories(file.getParent());
			try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(file)))) {
				out.writeInt(MAGIC);
				out.writeInt(cells.size());
				LongIterator it = cells.iterator();
				while (it.hasNext()) {
					out.writeLong(it.nextLong());
				}
				out.writeInt(factors.size());
				for (Long2FloatMap.Entry e : factors.long2FloatEntrySet()) {
					out.writeLong(e.getLongKey());
					out.writeFloat(e.getFloatValue());
				}
			}
			dirty = false;
		} catch (IOException ignored) {
			// pamięć jest "best effort" - brak zapisu nie powinien wywalić gry
		}
	}
}
