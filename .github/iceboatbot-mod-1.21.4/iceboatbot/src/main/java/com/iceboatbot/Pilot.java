package com.iceboatbot;

import net.minecraft.util.math.MathHelper;

/**
 * Planowanie jazdy: z mapy lodu (Grid) wyznacza kierunek jazdy i bezpieczną prędkość.
 *
 * Fizyka łódki na lodzie (uproszczona): łódka ślizga się, W daje tylko ~0.04 bloku/tick^2
 * przyspieszenia wzdłuż jej osi, a tarcie to ~2% prędkości na tick (1.1% na niebieskim lodzie).
 * Dlatego: (1) zakręty trzeba brać z wyprzedzeniem, (2) maksymalna prędkość w łuku
 * wynika z przyspieszenia bocznego, jakie da się wygenerować.
 */
public final class Pilot {
	public static final double LOOK = 64.0;
	private static final double STEP = 0.5;
	private static final int FAN_STEP_DEG = 5;

	/** Prędkość maksymalna (bloki/tick) - praktycznie "bez limitu" na prostych. */
	private static final double V_MAX = 1.0;
	/** Prędkość minimalna, do której zwalniamy przed ślepym zaułkiem. */
	private static final double V_MIN = 0.25;
	/** Przyspieszenie boczne (bloki/tick^2) przy zakrętach - nieco poniżej 0.04 z W. */
	private static final double A_LAT = 0.020;
	/** Maksymalna prędkość kątowa łódki (stopnie/tick) - powyżej nie dokręcamy. */
	private static final double YAW_RATE_MAX = 4.0;
	private static final int NODES = 9;

	public static final class Plan {
		public boolean ok;
		public double pathYaw;     // kierunek, w którym chcemy jechać
		public double aimYaw;      // kierunek, w który ma być skierowana łódka (ciąg)
		public double speedLimit;  // bloki/tick
		public double freeAhead;   // wolny dystans w wybranym kierunku
		public boolean steerNeed;  // czy trzeba skorygować kierunek ruchu
	}

	private Pilot() {
	}

	/** Które klawisze wcisnąć w tym ticku: {W, S, A, D}. */
	public static boolean[] control(Plan plan, double boatYaw, double yawVel, double speed) {
		// skręt: prawie "time-optimal" dla układu z bezwładnością (prawo przełączania e - v^2/2)
		double e = MathHelper.wrapDegrees((float) (plan.aimYaw - boatYaw));
		double bd = Math.signum(yawVel) * yawVel * yawVel / 2.0;
		double sw = e - bd;
		double eps = 0.9;
		boolean right = sw > eps && yawVel < YAW_RATE_MAX;
		boolean left = sw < -eps && yawVel > -YAW_RATE_MAX;

		// prędkość
		double limit = plan.speedLimit;
		boolean fwd = speed < limit || (plan.steerNeed && speed < limit + 0.08);
		boolean back = speed > limit + 0.15;
		if (Math.abs(e) > 70.0 || back) {
			fwd = false;
		}
		return new boolean[] {fwd, back, left, right};
	}

	public static double rayDist(Grid g, double x, double z, double yaw, double hw) {
		double r = Math.toRadians(yaw);
		double dx = -Math.sin(r), dz = Math.cos(r);
		double rx = -Math.cos(r), rz = -Math.sin(r);
		for (double t = 1.0; t <= LOOK; t += STEP) {
			double px = x + dx * t, pz = z + dz * t;
			if (!g.isFree(px, pz)) {
				return t - STEP;
			}
			if (t >= 2.0 && (!g.isFree(px + rx * hw, pz + rz * hw) || !g.isFree(px - rx * hw, pz - rz * hw))) {
				return t - STEP;
			}
		}
		return LOOK;
	}

	/** Zwraca {yaw, dystans}. Wybiera środek najdłuższego "okna" wolnej przestrzeni. */
	private static double[] chooseHeading(Grid g, double x, double z, double centerYaw, int halfFanDeg, double hw0) {
		double[] tries = {hw0, 1.0, 0.8, 0.6};
		int half = halfFanDeg / FAN_STEP_DEG;
		int n = half * 2 + 1;
		double[] d = new double[n];
		double max = 0;
		for (int ti = 0; ti < tries.length; ti++) {
			double hw = Math.min(tries[ti], hw0);
			max = 0;
			for (int k = 0; k < n; k++) {
				d[k] = rayDist(g, x, z, centerYaw + (k - half) * FAN_STEP_DEG, hw);
				max = Math.max(max, d[k]);
			}
			if (max >= 6.0) {
				break;
			}
		}
		int best = half;
		for (int k = 0; k < n; k++) {
			boolean better = d[k] > d[best] + 1e-9
				|| (Math.abs(d[k] - d[best]) < 1e-9 && Math.abs(k - half) < Math.abs(best - half));
			if (better) {
				best = k;
			}
		}
		double thr = max * 0.9;
		int l = best, r = best;
		while (l > 0 && d[l - 1] >= thr) {
			l--;
		}
		while (r < n - 1 && d[r + 1] >= thr) {
			r++;
		}
		int mid = (l + r) / 2;
		return new double[] {centerYaw + (mid - half) * FAN_STEP_DEG, d[mid]};
	}

	/**
	 * @param speed      prędkość pozioma łódki (bloki/tick)
	 * @param velYaw     kierunek ruchu (yaw w stopniach); gdy stoimy - yaw łódki
	 * @param decel      spadek prędkości na blok przy toczeniu się (0.02 lód, 0.011 niebieski lód)
	 * @param aggress    mnożnik "agresywności" z panelu (np. 0.6 - 1.6)
	 * @param memory     nauczone mnożniki prędkości
	 */
	public static Plan plan(Grid g, double x, double z, double speed, double velYaw, double boatYaw,
							double decel, double aggress, TrackMemory memory) {
		Plan plan = new Plan();
		double hw = 1.05 + 0.35 * Math.min(speed, 2.5);
		double h = speed > 0.12 ? velYaw : boatYaw;
		double x0 = x, z0 = z;
		double s = 0;
		double vLimit = V_MAX;
		double prevH = h;
		double firstH = h, firstD = 0;
		double lastD = LOOK;

		for (int i = 0; i < NODES; i++) {
			double[] c = chooseHeading(g, x0, z0, h, i == 0 ? (speed < 0.15 ? 180 : 105) : 60, hw);
			double hi = c[0], di = c[1];
			if (i == 0) {
				firstH = hi;
				firstD = di;
				if (di < 2.0) {
					plan.ok = false;
					return plan;
				}
			}
			double turn = Math.abs(MathHelper.wrapDegrees((float) (hi - prevH)));
			double adv = Math.max(3.0, Math.min(8.0, di * 0.35));
			// promień łuku na tym odcinku -> maksymalna prędkość z przyspieszenia bocznego
			double turnRad = Math.toRadians(turn);
			double vNode = turnRad < 0.02 ? V_MAX : Math.sqrt(A_LAT * aggress * adv / turnRad);
			vLimit = Math.min(vLimit, vNode + decel * s);

			double r = Math.toRadians(hi);
			x0 += -Math.sin(r) * adv;
			z0 += Math.cos(r) * adv;
			s += adv;
			prevH = hi;
			h = hi;
			lastD = di;
			if (di < adv + 2.0) {
				break; // dalej planu nie ma - ściana tuż za węzłem
			}
		}

		// koniec toru / ślepy zaułek na końcu planu: zwolnij tak, by się zatrzymać przed ścianą
		if (lastD < 20.0) {
			vLimit = Math.min(vLimit, V_MIN + decel * Math.max(0.0, s + lastD - 8.0));
		}

		// ściana w kierunku ruchu: nie da się jej ominąć szybciej niż pozwala przyspieszenie boczne
		if (speed > 0.1) {
			double dv = rayDist(g, x, z, velYaw, 0.9);
			if (dv < LOOK) {
				double vCorner = Math.sqrt(A_LAT * aggress * 5.0);
				vLimit = Math.min(vLimit, vCorner + decel * Math.max(0.0, dv - 6.0));
			}
		}

		// nauczony mnożnik: bierzemy gorszy z "tu" i "kawałek dalej"
		double rr = Math.toRadians(firstH);
		int ax = MathHelper.floor(x - Math.sin(rr) * 14.0);
		int az = MathHelper.floor(z + Math.cos(rr) * 14.0);
		double m = Math.min(memory.factor(MathHelper.floor(x), MathHelper.floor(z)), memory.factor(ax, az));
		vLimit = Math.max(V_MIN, vLimit * m);

		double phi = speed > 0.15 ? MathHelper.wrapDegrees((float) (firstH - velYaw)) : 0.0;
		double lean = MathHelper.clamp(0.8 * phi, -45.0, 45.0);

		plan.ok = true;
		plan.pathYaw = firstH;
		plan.aimYaw = firstH + lean;
		plan.speedLimit = vLimit;
		plan.freeAhead = firstD;
		plan.steerNeed = Math.abs(phi) > 6.0;
		return plan;
	}
}
