import com.github.shariest.g70.car3d.CarCamera;
import com.github.shariest.g70.car3d.CarModel;
import com.github.shariest.g70.car3d.CarState;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** 내 차 on a Genesis G70: the fork's own mesh (scripts/car3d_g70.py) has the size, parts, hinges and lamps the viewer expects. */
public class Car3DG70Test {
    static final float LENGTH = 4.685f, WIDTH = 1.850f, HEIGHT = 1.400f, WHEELBASE = 2.835f, TYRE_RADIUS = 0.3313f;   // 225/40 R19
    static final int[] DOORS = {CarModel.DOOR_L, CarModel.DOOR_RF, CarModel.DOOR_RR, CarModel.DOOR_LR};

    static void check(boolean v, String message) { if (!v) throw new AssertionError(message); }
    static boolean near(float a, float b, float tolerance) { return Math.abs(a - b) <= tolerance; }

    private static boolean glassOf(CarModel m, int door) {
        for (CarModel.Chunk c : m.chunks) if (c.motion == CarModel.HINGE && c.program == CarModel.GLASS && c.corner == door) return true;
        return false;
    }
    public static void main(String[] args) throws Exception {
        Path assets = Paths.get(System.getProperty("g70.root", "."), "apps/dashboard/assets/car3d");
        byte[] data = Files.readAllBytes(assets.resolve("g70.bin"));
        check(new String(data, 0, 4, "US-ASCII").equals("VN3D") && ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).getInt(4) == CarModel.VERSION, "header and version");
        CarModel m = CarModel.parse(data);
        check(m.triangles > 15000 && m.triangles < 40000, "light enough for the head unit: " + m.triangles);

        int[] body = new int[CarModel.HINGES], glass = new int[CarModel.HINGES], paint = new int[CarModel.HINGES], vertices = new int[CarModel.HINGES];
        int[] wheels = new int[4], groups = new int[CarState.GROUPS];
        float[][] hinge = new float[CarModel.HINGES][], axle = new float[4][];
        float[] ahead = new float[CarModel.HINGES], behind = new float[CarModel.HINGES];   // how far each hinged part reaches before / behind its hinge
        float minX = 9, maxX = -9, minY = 9, maxY = -9, minZ = 9, maxZ = -9, mirrorX = 0, tyreX = 0;
        boolean callipers = false;
        for (CarModel.Chunk c : m.chunks) {
            ByteBuffer v = c.vertexData.duplicate().order(ByteOrder.nativeOrder()), index = c.indexData.duplicate().order(ByteOrder.nativeOrder());
            for (int k = 0; k < c.indices; k++) check((index.getShort(2 * k) & 0xffff) < c.vertices, "index in range");
            boolean hinged = c.motion == CarModel.HINGE, mirror = hinged && (c.corner == CarModel.MIRROR_L || c.corner == CarModel.MIRROR_R);
            callipers |= c.motion == CarModel.CALLIPER;
            if (c.motion == CarModel.WHEEL) { check(c.program == CarModel.BODY, "a wheel is one body part (one blur disc)"); wheels[c.corner]++; axle[c.corner] = new float[] {c.px, c.py, c.pz}; }
            if (hinged) {
                hinge[c.corner] = new float[] {c.px, c.py, c.pz};
                if (c.program == CarModel.BODY) { body[c.corner]++; vertices[c.corner] = c.vertices; }
                if (c.program == CarModel.GLASS) glass[c.corner]++;
            }
            for (int i = 0; i < c.vertices; i++) {
                int at = i * CarModel.STRIDE;
                float lx = v.getFloat(at), ly = v.getFloat(at + 4), lz = v.getFloat(at + 8), x = lx + c.px, y = ly + c.py, z = lz + c.pz;
                float nx = v.getShort(at + 12) / 32767f, ny = v.getShort(at + 14) / 32767f, nz = v.getShort(at + 16) / 32767f;
                check(near(nx * nx + ny * ny + nz * nz, 1f, 0.01f), "unit normal");
                int g = v.getShort(at + 18) & 0xffff;
                check(g < CarState.GROUPS, "lamp group in range");
                if (c.program == CarModel.LAMP || g == 8) groups[g]++;
                if (c.program == CarModel.LAMP && g == CarState.TURN_L) check(x > 0, "left turn lamps on the car's left (+X)");
                if (c.program == CarModel.LAMP && g == CarState.TURN_R) check(x < 0, "right turn lamps on the car's right");
                if (c.program == CarModel.LAMP && g == CarState.HEAD) check(z > 1.8f, "headlamps at the front");
                if (c.program == CarModel.LAMP && (g == CarState.TAIL || g == CarState.REVERSE)) check(z < -1.8f, "tail and reversing lamps at the back");
                if (hinged && g == 8) paint[c.corner]++;
                if (hinged) { ahead[c.corner] = Math.max(ahead[c.corner], lz); behind[c.corner] = Math.max(behind[c.corner], -lz); }
                if (mirror) { mirrorX = Math.max(mirrorX, Math.abs(x)); continue; }   // the published width is without the mirrors
                if (c.motion == CarModel.WHEEL) {
                    tyreX = Math.max(tyreX, Math.abs(x));
                    check(Math.hypot(ly, lz) < TYRE_RADIUS + 0.001, "a wheel turns about its centre");
                }
                minX = Math.min(minX, x); maxX = Math.max(maxX, x); minY = Math.min(minY, y); maxY = Math.max(maxY, y); minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
            }
        }

        // published size: 4,685 x 1,850 x 1,400 mm, standing on the ground, centred
        check(near(maxZ - minZ, LENGTH, 0.02f) && near(maxZ + minZ, 0, 0.02f), "length: " + (maxZ - minZ));
        check(near(maxX - minX, WIDTH, 0.02f) && near(maxX + minX, 0, 0.001f), "width without mirrors: " + (maxX - minX));
        check(near(maxY, HEIGHT, 0.02f) && near(minY, 0, 0.002f), "height: " + maxY);
        check(mirrorX * 2 > WIDTH + 0.15f && mirrorX * 2 < WIDTH + 0.35f, "the mirrors stand out of the body: " + mirrorX * 2);

        // four wheels on the published wheelbase, inside the arches
        check(!callipers, "this mesh has no callipers");
        for (int k = 0; k < 4; k++) {
            check(wheels[k] == 1, "one wheel at corner " + k);
            check(near(axle[k][1], TYRE_RADIUS, 0.001f), "axle at the tyre's radius (225/40 R19)");
            check((k == CarModel.FL || k == CarModel.RL) == (axle[k][0] > 0) && (k <= CarModel.FR) == (axle[k][2] > 0), "corner " + k + " in its place");
        }
        check(near(axle[CarModel.FL][2] - axle[CarModel.RL][2], WHEELBASE, 0.001f) && near(axle[CarModel.FR][2] - axle[CarModel.RR][2], WHEELBASE, 0.001f), "wheelbase");
        check(axle[CarModel.FL][0] == -axle[CarModel.FR][0] && axle[CarModel.RL][0] == -axle[CarModel.RR][0], "axles centred");
        check(tyreX < maxX && tyreX > maxX - 0.05f, "tyres inside the arches, near the body side: " + tyreX);

        // four doors each on its own hinge with its own window, bonnet, boot lid, two mirrors, the engine bay
        for (int d : DOORS) {
            check(body[d] == 1 && glass[d] == 1 && paint[d] > 0, "door " + d + ": a painted panel and its own glass");
            check(near(hinge[d][1], 0.62f, 0.1f) && Math.abs(hinge[d][0]) > 0.85f && Math.abs(hinge[d][0]) < maxX + 0.001f, "door " + d + " hinged on the body side");
            check(ahead[d] < 0.02f && behind[d] > 0.8f, "door " + d + " hangs behind its hinge (the leading edge)");
        }
        check(hinge[CarModel.DOOR_L][0] > 0 && hinge[CarModel.DOOR_LR][0] > 0 && hinge[CarModel.DOOR_RF][0] < 0 && hinge[CarModel.DOOR_RR][0] < 0, "doors on their sides");
        check(hinge[CarModel.DOOR_L][2] > 0.6f && hinge[CarModel.DOOR_RF][2] == hinge[CarModel.DOOR_L][2], "front doors hinged behind the front wheels");
        check(hinge[CarModel.DOOR_LR][2] < 0 && hinge[CarModel.DOOR_LR][2] > -0.6f && hinge[CarModel.DOOR_RR][2] == hinge[CarModel.DOOR_LR][2], "rear doors hinged at the B-pillar");
        check(vertices[CarModel.DOOR_L] == vertices[CarModel.DOOR_RF] && vertices[CarModel.DOOR_LR] == vertices[CarModel.DOOR_RR], "left and right doors mirror each other");
        check(body[CarModel.BONNET] == 1 && paint[CarModel.BONNET] > 0 && hinge[CarModel.BONNET][0] == 0 && behind[CarModel.BONNET] < 0.02f && ahead[CarModel.BONNET] > 0.8f
            && hinge[CarModel.BONNET][2] > 0.7f && hinge[CarModel.BONNET][2] < 1.3f && hinge[CarModel.BONNET][1] > 0.85f, "bonnet hinged at its rear corners");
        check(body[CarModel.HATCH] == 1 && paint[CarModel.HATCH] > 0 && hinge[CarModel.HATCH][0] == 0 && ahead[CarModel.HATCH] < 0.02f && behind[CarModel.HATCH] > 0.4f
            && hinge[CarModel.HATCH][2] < -1.4f && hinge[CarModel.HATCH][1] > 0.95f, "boot lid hinged at its front corners, under the rear window");
        check(body[CarModel.MIRROR_L] == 1 && body[CarModel.MIRROR_R] == 1 && hinge[CarModel.MIRROR_L][0] > 0.8f && hinge[CarModel.MIRROR_R][0] == -hinge[CarModel.MIRROR_L][0]
            && hinge[CarModel.MIRROR_L][1] > 0.9f && hinge[CarModel.MIRROR_L][2] < hinge[CarModel.DOOR_L][2], "mirrors on the front doors");
        check(body[CarModel.ENGINE] == 1 && hinge[CarModel.ENGINE][0] == 0 && hinge[CarModel.ENGINE][1] == 0 && hinge[CarModel.ENGINE][2] == 0, "the engine bay is not moved");

        // lamps: every group the viewer lights, with a halo each
        for (int g : new int[] {CarState.HEAD, CarState.POSITION, CarState.TAIL, CarState.STOP, CarState.TURN_L, CarState.TURN_R, CarState.REVERSE, 8})
            check(groups[g] > 0, "lamp group has vertices: " + g);
        boolean[] spot = new boolean[CarState.GROUPS];
        int plateLamps = 0, repeaters = 0;
        for (CarModel.Spot s : m.spots) {
            spot[s.group] = true;
            check(s.hinge < CarModel.HINGES && s.hinge != CarModel.ENGINE, "a halo rides on the body or a part that opens");
            if (s.group == CarState.TURN_L) check(s.x > 0, "left halos on the left");
            if (s.group == CarState.TURN_R) check(s.x < 0, "right halos on the right");
            if (s.group == CarState.HEAD) check(s.z > 1.8f && s.nz > 0 && s.hinge < 0, "headlamps shine forward");
            if (s.group == CarState.TAIL || s.group == CarState.REVERSE) check(s.z < -1.8f && s.nz < 0, "tail lamps shine back");
            if (s.hinge == CarModel.MIRROR_L || s.hinge == CarModel.MIRROR_R) { repeaters++; check(s.group == (s.hinge == CarModel.MIRROR_L ? CarState.TURN_L : CarState.TURN_R), "mirror repeaters fold with the mirrors"); }
            if (s.gain < 1f) { plateLamps++; check(s.group == CarState.POSITION && s.hinge == CarModel.HATCH && s.gain > 0.1f && s.gain < 0.5f, "dim plate lamps on the boot lid"); }
        }
        for (int g = CarState.HEAD; g <= CarState.REVERSE; g++) check(spot[g], "halo for lamp group " + g);
        check(plateLamps == 2 && repeaters == 2, "two plate lamps, two mirror repeaters");

        // number plates for CarPlate: the front one on the bumper, the rear one on the boot lid and lit with the tail lamps
        int front = 0, rear = 0;
        for (CarModel.Chunk c : m.chunks) if (c.program == CarModel.PLATE) {
            ByteBuffer v = c.vertexData.duplicate().order(ByteOrder.nativeOrder());
            boolean lid = c.motion == CarModel.HINGE && c.corner == CarModel.HATCH;
            check(c.vertices == 4 && c.indices == 6 && (lid || c.motion == CarModel.FIXED), "one plate, on the body or the boot lid");
            for (int i = 0; i < 4; i++) {
                int at = i * CarModel.STRIDE;
                float x = v.getFloat(at) + c.px, y = v.getFloat(at + 4) + c.py, z = v.getFloat(at + 8) + c.pz;
                float u = (v.getShort(at + 24) & 0xffff) / 65535f, w = (v.getShort(at + 26) & 0xffff) / 65535f;
                check(near(Math.abs(x), 0.26f, 0.001f) && (u == 0 || u == 1) && (w == 0 || w == 1), "a 520 mm plate, the picture across it");
                check(lid ? z < -2.2f && z >= -LENGTH / 2 : z > 2.2f && z <= LENGTH / 2, "the plate lies on the nose / tail, inside the car's length: " + z);
                check((u == 1) == (lid ? x < 0 : x > 0), "the plate reads left to right from outside");
                check((v.getShort(at + 18) & 0xffff) == (lid ? CarState.POSITION : CarState.NONE), "only the rear plate is lit");
            }
            if (lid) rear++; else front++;
        }
        check(front == 1 && rear == 1, "a front and a rear plate");

        // the lamp atlas: flat cells in a power-of-two picture (GLES 2.0 mipmaps)
        for (String name : new String[] {"g70_lamp_base.png", "g70_lamp_glow.png"}) {
            java.awt.image.BufferedImage image = javax.imageio.ImageIO.read(assets.resolve(name).toFile());
            check(image != null && image.getWidth() == 64 && image.getHeight() == 8, name);
            check((image.getRGB(4, 4) & 0xffffff) != (image.getRGB(12, 4) & 0xffffff) && image.getRGB(8, 0) == image.getRGB(15, 7), name + ": one colour per 8 px cell");
        }

        // the hinge tables cover the rear left door, the mirror image of the rear right one; it opens at a door's pace
        check(CarState.OPENINGS == CarModel.HINGES && CarState.HINGE_AXIS.length == CarModel.HINGES && CarState.HINGE_DEG.length == CarModel.HINGES
            && CarState.HINGE_PARENT.length == CarModel.HINGES, "a row per hinge number");
        for (int k = 0; k < 3; k++) check(CarState.HINGE_AXIS[CarModel.DOOR_LR][k] == -CarState.HINGE_AXIS[CarModel.DOOR_RR][k] || CarState.HINGE_AXIS[CarModel.DOOR_RR][k] == 0, "mirrored axis");
        check(CarState.HINGE_DEG[CarModel.DOOR_LR] == CarState.HINGE_DEG[CarModel.DOOR_RR] && CarState.HINGE_PARENT[CarModel.DOOR_LR] < 0, "same swing, mounted on the body");
        CarState s = new CarState(); long t = 1000;
        s.update(null, 0, t);
        s.update(null, CarState.TEST_DOOR_LR, t += 300);
        check(s.open[CarModel.DOOR_LR] > 0.2f && s.open[CarModel.DOOR_LR] < 0.5f && s.animating(), "the rear left door swings at a door's pace, not a mirror's");
        for (int i = 0; i < 10; i++) s.update(null, CarState.TEST_DOOR_LR, t += 100);
        for (int h = 0; h < CarState.OPENINGS; h++) check(s.open[h] == (h == CarModel.DOOR_LR ? 1 : 0), "only the rear left door opened: " + h);
        check(near(s.hingeDeg(CarModel.DOOR_LR), CarState.HINGE_DEG[CarModel.DOOR_LR], 0.01f) && s.hingeDeg(CarModel.ENGINE) == 0, "fully open; the engine bay never swings");
        int all = CarState.TEST_DOOR_L | CarState.TEST_DOOR_RF | CarState.TEST_DOOR_RR | CarState.TEST_DOOR_LR | CarState.TEST_BONNET | CarState.TEST_HATCH;
        for (int i = 0; i < 12; i++) s.update(null, all, t += 100);
        for (int d : DOORS) check(s.open[d] == 1, "all four doors open");
        check(s.open[CarModel.BONNET] == 1 && s.open[CarModel.HATCH] == 1 && s.open[CarModel.ENGINE] == 0 && s.open[CarModel.MIRROR_L] == 0, "bonnet and boot lid open, nothing else");

        // what the car reports (parts in the guided capture's order) opens the same hinges as the buttons; a window hides its door's glass
        CarState b = new CarState(); long tb = 1000;
        b.update(null, 0, tb);
        b.body(1 << 2 | 1 << 4 | 1 << 7);   // rear left door, boot, front right window
        for (int i = 0; i < 12; i++) b.update(null, 0, tb += 100);
        for (int h = 0; h < CarState.OPENINGS; h++) check(b.open[h] == (h == CarModel.DOOR_LR || h == CarModel.HATCH ? 1 : 0), "reported open: " + h);
        check(b.windowsDown == 1 << CarModel.DOOR_RF, "the front right window is down");
        b.body(1 << 0 | 1 << 1 | 1 << 3 | 1 << 5 | 1 << 6 | 1 << 8 | 1 << 9);
        check(b.opened == (1 << CarModel.DOOR_L | 1 << CarModel.DOOR_RF | 1 << CarModel.DOOR_RR | 1 << CarModel.BONNET)
            && b.windows == (1 << CarModel.DOOR_L | 1 << CarModel.DOOR_LR | 1 << CarModel.DOOR_RR), "every part has its hinge");
        b.body(0);
        b.update(null, CarState.TEST_WINDOWS, tb += 100);
        int doors = 0;
        for (int d : DOORS) { doors |= 1 << d; check(glassOf(m, d), "door " + d + " has glass of its own to leave out"); }
        check(b.windowsDown == doors, "the 창문 button lowers all four");
        for (int i = 0; i < 12; i++) b.update(null, 0, tb += 100);
        for (int h = 0; h < CarState.OPENINGS; h++) check(b.open[h] == 0, "shut again: " + h);
        check(b.windowsDown == 0, "windows up again");

        // the automatic camera's wheel shot moves forward to the G70's front wheel; the other shots are as they were
        CarCamera plain = new CarCamera(), g70 = new CarCamera();
        g70.wheelAhead = 0.26f;
        for (int time = 0; time < CarCamera.CUTS[CarCamera.LABELS.length]; time += 200) {
            check(plain.update(true, 40, 0, 1000 + time) && g70.update(true, 40, 0, 1000 + time) && plain.shot == g70.shot, "same cut");
            for (int i = 0; i < 7; i++)
                check(g70.pose[i] == plain.pose[i] + (plain.shot == CarCamera.WHEEL && (i == 2 || i == 5) ? 0.26f : 0f), "shot " + plain.shot + " value " + i);
            if (g70.shot == CarCamera.WHEEL)
                check(Math.abs(g70.pose[5] - axle[CarModel.FL][2]) < 0.15f && Math.abs(g70.pose[3] - axle[CarModel.FL][0]) < 0.1f, "the wheel shot looks at the front left wheel");
        }
        System.out.println("PASS: G70 3D car mesh (" + m.triangles + " triangles, " + m.chunks.length + " parts), size, wheelbase, four doors, bonnet, boot lid, mirrors, lamps and plates");
    }
}
