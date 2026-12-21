import com.github.shariest.g70.neondrive.DriveSignals;
import com.github.shariest.g70.vehicle.DashboardPage;
import com.github.shariest.g70.vehicle.GaugeLayout;
import com.github.shariest.g70.vehicle.OverviewLayout;
import com.github.shariest.g70.vehicle.Telemetry;
import com.github.shariest.g70.vehicle.Tiles;
import com.github.shariest.g70.vehicle.VehicleProfile;

/** The other pages read the G70 the way Performance (checked on the car) does: the gear with its lever, and Neon Drive
 *  from the same Telemetry instead of its demo. Frames follow the layouts in Telemetry.hscanG70. */
public final class G70PageConsistencyTest {
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    private static byte[] frame(int at, int value) { byte[] b = new byte[8]; b[at] = (byte) value; return b; }
    /** PerformanceRenderer's gear box. */
    private static String performanceGear(Telemetry t, long now) {
        Telemetry.Sample g = t.sample(8, now), s = t.sample(Telemetry.GEAR_SELECTOR, now);
        return Telemetry.gearText(g.valid ? g.value : Float.NaN, s.valid ? s.value : Float.NaN, VehicleProfile.active);
    }

    public static void main(String[] args) {
        VehicleProfile.active = VehicleProfile.G70;   // before DashboardPage loads: it fixes the G70's page list then
        check(DashboardPage.COUNT == 23 && DashboardPage.normalize(DashboardPage.CAR3D) == DashboardPage.OVERVIEW, "no 내 차 page on a G70");
        for (int page : DashboardPage.naturalOrder()) check(page != DashboardPage.CAR3D, "내 차 left out of the G70 list");
        OverviewLayout overview = new OverviewLayout();
        for (int i = 0; i < overview.count(); i++) check(!Telemetry.noSource(overview.signalAt(i)), "overview card the G70 never fills: " + overview.signalAt(i));
        GaugeLayout gauges = new GaugeLayout();
        gauges.set(8, Telemetry.POWER, 2);   // an old saved default
        for (int i = 0; i < GaugeLayout.SLOTS; i++) check(!Telemetry.noSource(gauges.signal(i)), "gauge the G70 never fills: " + gauges.signal(i));
        Telemetry t = new Telemetry();
        DriveSignals neon = new DriveSignals();
        neon.follow(t);
        long now = 1000;
        check(!neon.snapshot(now).live, "nothing received yet: Neon waits instead of showing values");

        int[][] states = {{0, -1, DriveSignals.GEAR_P}, {7, -1, DriveSignals.GEAR_R}, {6, -1, DriveSignals.GEAR_NEUTRAL}, {5, 4, 4}, {12, 7, 7}};
        String[] shown = {"P", "R", "N", "4", "7"};
        for (int i = 0; i < states.length; i++) {
            now += 100;
            t.hscanG70(0x1c, frame(1, states[i][0]), now);
            if (states[i][1] > 0) t.hscanG70(0x1e, frame(2, states[i][1] << 4), now);
            String expected = performanceGear(t, now);
            check(shown[i].equals(expected), "Performance gear " + expected);
            check(expected.equals(Tiles.text(8, t.snapshot(now), null)), "tile gear matches Performance: " + Tiles.text(8, t.snapshot(now), null));
            check(neon.snapshot(now).gear == states[i][2], "Neon gear " + neon.snapshot(now).gear + " for " + expected);
        }

        now += 100;
        t.hscanG70(0x18, new byte[]{(byte) 0x2c, 0x01, 0, 0, 0}, now);   // 30.0° raw (left)
        t.hscanG70(0x0b, frame(2, 0x40), now);                           // rpm frame: the G70 speed unit is km/h
        t.speed(57, now);
        DriveSignals.Snapshot n = neon.snapshot(now);
        check(n.live, "Neon is live on G70 readings");
        check(n.steerDeg == Telemetry.displayValue(Telemetry.STEERING, t.sample(Telemetry.STEERING, now).value), "Neon steering sign as Performance: " + n.steerDeg);
        check(n.speedKmh == 57f && !n.mph, "Neon speed is the dashboard speed");

        VehicleProfile.active = VehicleProfile.VELOSTER_N;
        Telemetry v = new Telemetry();
        byte[] add = new byte[19]; add[4] = 3;
        v.additional(add, 2000);
        check("3".equals(Tiles.text(8, v.snapshot(2000), null)) && "3".equals(Tiles.text(8, 3f)), "Veloster N gear tile unchanged");
        System.out.println("PASS: G70 gear on every page, Neon Drive readings match Performance, G70 layouts hold only G70 readings, no 내 차");
    }
}
