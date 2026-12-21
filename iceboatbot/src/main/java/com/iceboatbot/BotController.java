package com.iceboatbot;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.AbstractBoatEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** Stan bota + pętla sterowania wywoływana co tick klienta. */
public final class BotController {
	public enum State {OFF, WAITING, DRIVING}

	private static final int SCAN_EVERY = 2;

	private static boolean enabled;
	private static boolean wasInBoat;
	private static boolean keysOverridden;
	private static State state = State.OFF;
	private static String status = "Wyłączony";
	private static double aggressiveness = 1.0;

	private static TrackMemory memory;
	private static String memoryKey = "";

	private static Grid grid;
	private static int gridAge;
	private static int floorY;

	private static float lastYaw;
	private static boolean haveLastYaw;
	private static boolean lastCollision;
	private static int ticks;

	// uczenie
	private static final ArrayDeque<double[]> trail = new ArrayDeque<>();
	private static long currentRegion = Long.MIN_VALUE;
	private static boolean regionIncident;

	private BotController() {
	}

	public static boolean isEnabled() {
		return enabled;
	}

	public static State getState() {
		return state;
	}

	public static String getStatus() {
		return status;
	}

	public static double getAggressiveness() {
		return aggressiveness;
	}

	public static void changeAggressiveness(double delta) {
		aggressiveness = MathHelper.clamp(Math.round((aggressiveness + delta) * 10.0) / 10.0, 0.4, 1.0);
	}

	public static int knownCells() {
		return memory == null ? 0 : memory.cellCount();
	}

	public static void start() {
		enabled = true;
		wasInBoat = false;
		haveLastYaw = false;
		grid = null;
		trail.clear();
		state = State.WAITING;
		status = "Czekam aż wsiądziesz do łódki";
	}

	public static void stop() {
		if (enabled) {
			disable("Zatrzymany");
		}
	}

	public static void clearMemory() {
		MinecraftClient mc = MinecraftClient.getInstance();
		ensureMemory(mc);
		if (memory != null) {
			memory.clear();
		}
	}

	private static void disable(String reason) {
		enabled = false;
		wasInBoat = false;
		state = State.OFF;
		status = reason;
		releaseKeys();
		if (memory != null) {
			memory.save();
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null) {
			mc.player.sendMessage(Text.literal("Ice Boat Bot: " + reason), true);
		}
	}

	public static void onDisconnect() {
		if (enabled) {
			enabled = false;
			wasInBoat = false;
			state = State.OFF;
			status = "Wyłączony";
		}
		releaseKeys();
		if (memory != null) {
			memory.save();
		}
		memory = null;
		memoryKey = "";
		grid = null;
	}

	public static void shutdown() {
		releaseKeys();
		if (memory != null) {
			memory.save();
		}
	}

	private static void releaseKeys() {
		if (keysOverridden) {
			KeyBinding.updatePressedStates();
			keysOverridden = false;
		}
	}

	private static void press(MinecraftClient mc, boolean fwd, boolean back, boolean left, boolean right) {
		GameOptions o = mc.options;
		o.forwardKey.setPressed(fwd);
		o.backKey.setPressed(back);
		o.leftKey.setPressed(left);
		o.rightKey.setPressed(right);
		keysOverridden = true;
	}

	private static String worldKey(MinecraftClient mc) {
		String k = "default";
		try {
			if (mc.getServer() != null) {
				k = "sp_" + mc.getServer().getSaveProperties().getLevelName();
			} else if (mc.getCurrentServerEntry() != null) {
				k = "mp_" + mc.getCurrentServerEntry().address;
			}
		} catch (Throwable ignored) {
			// zostaje "default"
		}
		return k.replaceAll("[^A-Za-z0-9._-]", "_");
	}

	private static void ensureMemory(MinecraftClient mc) {
		String key = worldKey(mc);
		if (memory == null || !key.equals(memoryKey)) {
			if (memory != null) {
				memory.save();
			}
			memory = new TrackMemory(key);
			memoryKey = key;
		}
	}

	/** Wołane na początku każdego ticka klienta - przed przetworzeniem wejścia gracza. */
	public static void tick(MinecraftClient mc) {
		if (!enabled) {
			return;
		}
		ClientPlayerEntity player = mc.player;
		ClientWorld world = mc.world;
		if (player == null || world == null) {
			enabled = false;
			state = State.OFF;
			status = "Wyłączony";
			return;
		}
		ticks++;

		Entity vehicle = player.getVehicle();
		AbstractBoatEntity boat = null;
		if (vehicle instanceof AbstractBoatEntity b && b.getControllingPassenger() == player) {
			boat = b;
		}

		if (boat == null) {
			if (wasInBoat) {
				disable("Wyszedłeś z łódki - bot wyłączony");
			} else {
				state = State.WAITING;
				status = "Czekam aż wsiądziesz do łódki";
				if (ticks % 10 == 0) {
					player.sendMessage(Text.literal("Ice Boat Bot: wsiądź do łódki na lodzie"), true);
				}
			}
			return;
		}
		wasInBoat = true;
		ensureMemory(mc);

		Vec3d vel = boat.getVelocity();
		double speed = Math.hypot(vel.x, vel.z);
		double bx = boat.getX(), bz = boat.getZ();
		float yaw = boat.getYaw();
		double yawVel = haveLastYaw ? MathHelper.wrapDegrees(yaw - lastYaw) : 0.0;
		lastYaw = yaw;
		haveLastYaw = true;

		int fy = TrackScanner.findFloorY(world, bx, boat.getY(), bz);
		if (fy == Integer.MIN_VALUE) {
			state = State.DRIVING;
			status = "Brak lodu pod łódką - czekam";
			press(mc, false, false, false, false);
			if (ticks % 10 == 0) {
				player.sendMessage(Text.literal("Ice Boat Bot: pod łódką nie ma lodu"), true);
			}
			return;
		}
		floorY = fy;

		int cx = MathHelper.floor(bx), cz = MathHelper.floor(bz);
		if (grid == null || ++gridAge >= SCAN_EVERY || gridFloorChanged(fy)) {
			grid = TrackScanner.scan(world, cx, cz, fy, memory);
			gridAge = 0;
			gridFloor = fy;
		}

		boolean blue = world.getBlockState(new BlockPos(cx, fy, cz)).isOf(Blocks.BLUE_ICE);
		double decel = blue ? 0.011 : 0.02;
		double velYaw = speed > 0.05 ? Math.toDegrees(Math.atan2(-vel.x, vel.z)) : yaw;

		learn(boat, speed, bx, bz);

		Pilot.Plan plan = Pilot.plan(grid, bx, bz, speed, velYaw, yaw, decel, aggressiveness, memory);
		state = State.DRIVING;
		if (!plan.ok) {
			status = "Brak drogi przed łódką - cofam";
			press(mc, false, speed < 0.3, false, false);
			return;
		}

		boolean[] k = Pilot.control(plan, yaw, yawVel, speed);
		press(mc, k[0], k[1], k[2], k[3]);

		status = String.format("Jadę %.1f bl/s (limit %.1f)", speed * 20.0, plan.speedLimit * 20.0);
		if (ticks % 4 == 0) {
			player.sendMessage(Text.literal("Ice Boat Bot: " + status), true);
		}
	}

	private static int gridFloor = Integer.MIN_VALUE;

	private static boolean gridFloorChanged(int fy) {
		return gridFloor != fy;
	}

	/** Uczenie: po kolizji obniżamy dozwoloną prędkość na ostatnim odcinku, po czystym przejeździe ją podnosimy. */
	private static void learn(AbstractBoatEntity boat, double speed, double bx, double bz) {
		trail.addLast(new double[] {bx, bz});
		while (trail.size() > 40) {
			trail.removeFirst();
		}

		boolean collision = boat.horizontalCollision;
		if (collision && !lastCollision && speed > 0.3) {
			Set<Long> done = new HashSet<>();
			for (double[] p : trail) {
				long key = TrackMemory.regionKey(MathHelper.floor(p[0]), MathHelper.floor(p[1]));
				if (done.add(key)) {
					memory.scaleRegion(key, 0.88f);
				}
			}
			regionIncident = true;
		}
		lastCollision = collision;

		long region = TrackMemory.regionKey(MathHelper.floor(bx), MathHelper.floor(bz));
		if (region != currentRegion) {
			if (currentRegion != Long.MIN_VALUE && !regionIncident) {
				memory.scaleRegion(currentRegion, 1.04f);
			}
			currentRegion = region;
			regionIncident = false;
		}
	}
}
