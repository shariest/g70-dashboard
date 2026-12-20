import com.github.shariest.g70.vehicle.Telemetry;

/** Packet fixtures exercise the documented layout; not claimed as new vehicle observations. */
public final class HscanTelemetryTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    private static void equal(Telemetry t,int id,float expected,long now){
        Telemetry.Sample s=t.sample(id,now);check(s.valid&&Math.abs(s.value-expected)<0.001,"signal "+id+" expected "+expected);
    }
    public static void main(String[] args){
        Telemetry t=new Telemetry();byte[] bat={0,0,74,64,31,0,0,0};
        t.hscanJsn(0x8a,7,bat,1000);t.hscanJsn(0xc7,0x87,bat,1000);t.hscanJsn(0xc7,7,new byte[9],1000);
        check(!t.sample(Telemetry.BAT_SOC,1000).seen,"wrong CID, TP or length cannot create values");
        t.hscanJsn(0xc7,7,bat,1000);equal(t,Telemetry.BAT_SOC,74,1000);equal(t,Telemetry.BAT_VOLTAGE,14,1000);
        t.hscanJsn(0xc7,7,bat,60000);equal(t,Telemetry.BAT_SOC,74,119999);
        check(!t.sample(Telemetry.BAT_SOC,120000).valid,"identical new frame refreshes, exact 60 seconds expires");
        bat[6]=(byte)128;t.hscanJsn(0xc7,7,bat,120001);check(!t.sample(Telemetry.BAT_SOC,120001).valid,"invalid sensor suppresses values");
        bat[6]=0;bat[7]=(byte)128;t.hscanJsn(0xc7,7,bat,120002);check(!t.sample(Telemetry.BAT_VOLTAGE,120002).valid,"sensor error suppresses voltage");
        bat[7]=0;bat[2]=(byte)255;t.hscanJsn(0xc7,7,bat,120003);check(!t.sample(Telemetry.BAT_SOC,120003).valid,"SOC sentinel suppressed");
        byte[] sas={0,0,30,0,0};t.hscanJsn(0xc7,0x53,sas,1000);equal(t,Telemetry.STEERING_SPEED,120,1000);
        sas[2]=(byte)255;t.hscanJsn(0xc7,0x53,sas,1001);check(!t.sample(Telemetry.STEERING_SPEED,1001).valid,"SAS sentinel suppressed");
        byte[] intake={0,0,104,0,0,0,0,0};t.hscanJsn(0xc7,0x23,intake,1000);equal(t,Telemetry.INTAKE,30,1000);
        intake[2]=(byte)255;t.hscanJsn(0xc7,0x23,intake,1001);check(!t.sample(Telemetry.INTAKE,1001).valid,"unverified IAT raw255 conservatively withheld");
        byte[] rss=new byte[8];t.hscanJsn(0xc7,0x5a,rss,1000);equal(t,Telemetry.TCS,0,1000);equal(t,Telemetry.ESC,0,1000);equal(t,Telemetry.ABS,0,1000);
        rss[1]=2;t.hscanJsn(0xc7,0x5a,rss,2000);equal(t,Telemetry.TCS,1,2000);equal(t,Telemetry.ABS,0,2000);
        rss[1]=0x44;t.hscanJsn(0xc7,0x5a,rss,3000);equal(t,Telemetry.TCS,0,3000);equal(t,Telemetry.ESC,1,3000);equal(t,Telemetry.ABS,1,3000);
        check(!t.sample(Telemetry.ESC,63000).valid,"status also expires without a fresh frame");
        java.util.Arrays.fill(rss,(byte)255);t.hscanJsn(0xc7,0x5a,rss,64000);check(!t.sample(Telemetry.ESC,64000).valid,"all-FF packet is unknown");
        byte[] wheels={0,(byte)0xc4,32,(byte)0x84,64,0x44,96,4};t.hscanJsn(0xc7,0x6e,wheels,1000);
        for(int i=0;i<4;i++)equal(t,3+i,32+i,1000);
        wheels[0]=(byte)255;wheels[1]=(byte)255;t.hscanJsn(0xc7,0x6e,wheels,2000);check(!t.sample(3,2000).valid,"wheel sentinel suppressed independently");equal(t,4,33,2000);
        byte[] elsd={0,(byte)0xd2,4,0,0,0,0,0};t.hscanJsn(0xc7,0x70,elsd,1000);
        check(!t.sample(Telemetry.ELSD,1000).seen,"unmapped MICOM frame never assigned to e-LSD");
        t.canFrame(0x3f0,elsd,2000);equal(t,Telemetry.ELSD,123.4f,2000);check(Telemetry.UNITS[Telemetry.ELSD].equals(""),"no invented e-LSD physical unit");
        check(t.history(Telemetry.ELSD,2000,60000).size()==1,"numeric candidate retained in history after explicit CAN input");
        t.clear();check(!t.sample(Telemetry.INTAKE,2000).seen&&!t.sample(Telemetry.TCS,2000).seen,"ignition reset clears extras");
        // Genesis G70 frames captured on 2026-12-16 (parked car); see docs/G70.md.
        com.github.shariest.g70.vehicle.VehicleProfile.active=com.github.shariest.g70.vehicle.VehicleProfile.G70;
        Telemetry g=new Telemetry();
        check(!Telemetry.noSource(Telemetry.AMBIENT)&&!g.sample(Telemetry.AMBIENT,0).seen,"G70 outside temperature starts empty");
        g.speed(0,3000);check(!g.sample(7,3000).valid,"G70 speed needs a unit");
        g.hscanG70(0x0b,hex("05 0d c4 0b 0d 0c 00 73"),3000);equal(g,0,753,3000);equal(g,7,0,3000);
        g.hscanG70(0x1d,hex("ff 00 00 00 ff 00 00 00"),4000);g.hscanG70(0x0b,new byte[7],4000);check(g.sample(0,4000).value==753,"turbine speed and wrong sizes never reach rpm");
        g.hscanG70(0x0b,hex("05 0d ff ff 0d 0c 00 73"),5000);check(!g.sample(0,5000).valid,"G70 rpm sentinel");
        g.hscanG70(0x0c,hex("0f 99 7f 14 11 30 33 14"),6000);equal(g,9,19.9206f,6000);equal(g,2,66.75f,6000);
        g.hscanG70(0x0c,hex("0f 99 7f 14 11 30 ff 14"),6001);check(!g.sample(9,6001).valid&&g.sample(2,6001).valid,"pedal sentinel only");
        g.hscanG70(0x15,hex("e7 83 7f 40 12 bf 8f 00"),7000);equal(g,10,116.8f,7000);equal(g,11,(999*0.01f-10.23f)/9.80665f,7000);equal(g,12,(1020*0.01f-10.23f)/9.80665f,7000);
        g.hscanG70(0x15,hex("e7 83 7f 40 52 bf 8f 00"),7001);check(!g.sample(10,7001).valid&&g.sample(11,7001).valid,"pressure status bit invalidates only pressure");
        String[] lever={"00 40 80 ff 6a 80 0b 30","00 47 80 ff 6b 74 0b 44","00 46 80 ff 6c 00 00 2c"};
        for(int i=0;i<3;i++){g.hscanG70(0x1c,hex(lever[i]),8000+i);equal(g,Telemetry.GEAR_SELECTOR,i,8000+i);
            check("PRN".substring(i,i+1).equals(Telemetry.gearText(Float.NaN,i,g.profile())),"lever "+i);check(!g.sample(8,8000+i).valid,"no forward gear in P/R/N");}
        g.hscanG70(0x1e,hex("ff 20 20 00 ff 00 04 b1"),8005);check(!g.sample(8,8005).valid,"gear frame ignored outside D and manual");
        g.hscanG70(0x1c,hex("00 45 80 ff 6c b0 0a 64"),8010);equal(g,Telemetry.GEAR_SELECTOR,3,8010);
        g.hscanG70(0x1e,hex("ff a0 10 80 ff 00 03 95"),8011);equal(g,8,1,8011);check("1".equals(Telemetry.gearText(1,3,g.profile())),"D shows the current gear");
        g.hscanG70(0x1c,hex("00 4c 80 ff 6c 00 00 cc"),8020);equal(g,Telemetry.GEAR_SELECTOR,4,8020);
        g.hscanG70(0x1e,hex("ff 20 20 00 ff 00 04 b1"),8021);equal(g,8,2,8021);
        g.hscanG70(0x1c,hex("00 43 80 ff 6c 00 00 cc"),8030);check(!g.sample(Telemetry.GEAR_SELECTOR,8030).valid&&!g.sample(8,8030).valid,"unknown lever code");
        check("8".equals(Telemetry.gearText(8,3,g.profile()))&&"—".equals(Telemetry.gearText(9,3,g.profile())),"eight forward gears");
        g.hscanG70(0x0d,hex("d8 53 00 8d 00 00 00 c5"),8500);equal(g,Telemetry.BAT_VOLTAGE,14.1f,8500);
        g.hscanG70(0x13,hex("80 8e 00 00 22 5b 01 00"),8600);equal(g,Telemetry.BOOST,0,8600);   // 34 kPa at idle: vacuum reads as zero boost
        g.hscanG70(0x13,hex("80 8e 00 00 e6 5b 01 00"),8601);equal(g,Telemetry.BOOST,(230-101.325f)/100,8601);
        g.hscanG70(0x13,hex("80 8e 00 00 ff 5b 01 00"),8602);check(!g.sample(Telemetry.BOOST,8602).valid,"pressure sentinel");
        g.hscanG70(0x18,hex("44 11 00 07 43"),9000);equal(g,Telemetry.STEERING,442.0f,9000);equal(g,Telemetry.STEERING_SPEED,0,9000);
        g.hscanG70(0x18,hex("97 ee 00 07 2b"),9001);equal(g,Telemetry.STEERING,-445.7f,9001);
        g.hscanG70(0x18,hex("8c 07 2d 07 29"),9002);equal(g,Telemetry.STEERING,193.2f,9002);equal(g,Telemetry.STEERING_SPEED,180,9002);
        g.hscanG70(0x18,hex("44 11 00 07 43 00 00 00"),9003);check(g.sample(Telemetry.STEERING,9003).value==193.2f,"8-byte 0x18 ignored");
        g.hscanG70(0x18,hex("ff 7f ff 07 00"),9004);check(!g.sample(Telemetry.STEERING,9004).valid&&!g.sample(Telemetry.STEERING_SPEED,9004).valid,"SAS11 sentinels");
        int[] psi={36,35,35,36};g.hscanG70(0x1f,hex("00 01 24 23 23 24"),9100);
        for(int i=0;i<4;i++)equal(g,Telemetry.TPMS_FL+i,psi[i],9100);
        g.hscanG70(0x1f,hex("00 00 ff ff ff ff"),9101);check(!g.sample(Telemetry.TPMS_FL,9101).valid&&!g.sample(Telemetry.TPMS_RR,9101).valid,"G70 TPMS absent flag withholds all four");
        g.hscanG70(0x1f,hex("00 01 ff 23 23 24"),9102);check(!g.sample(Telemetry.TPMS_FL,9102).valid&&g.sample(Telemetry.TPMS_FR,9102).valid&&g.sample(Telemetry.TPMS_FR,9102).value==35,"G70 TPMS missing sensor withheld per wheel, others kept");
        // EMS19, captured 2026-12-20 with the cluster at 95 °C, and cold on 2026-12-16.
        g.hscanG70(0x10,hex("00 00 b0 2f b4 00 56 64"),9150);equal(g,1,95,9150);
        g.hscanG70(0x10,hex("00 00 80 2f 78 80 77 a8"),9151);equal(g,1,50,9151);
        g.hscanG70(0x10,hex("00 00 b0 2f ff 00 56 64"),9152);check(!g.sample(1,9152).valid,"oil temperature sentinel");
        // EMS15, captured 2026-12-20.
        check(!Telemetry.noSource(Telemetry.INTAKE),"G70 offers intake temperature");
        g.hscanG70(0x0e,hex("00 00 8a 1f 13 08 69 01"),9160);equal(g,Telemetry.INTAKE,55.5f,9160);
        g.hscanG70(0x0e,hex("00 00 ff 1f 13 08 69 01"),9161);check(!g.sample(Telemetry.INTAKE,9161).valid,"intake temperature sentinel");
        // FATC11, captured 2026-12-18. Byte 4 differs from the outside temperature in byte 3.
        g.hscanG70(0x16,hex("12 2b 25 56 54 20 00 3e"),9200);equal(g,Telemetry.AMBIENT,3,9200);
        g.hscanG70(0x16,hex("0b 2b 25 54 53 20 00 22"),9300);equal(g,Telemetry.AMBIENT,2,9300);
        g.units(new byte[]{2,60,0},9400);equal(g,Telemetry.AMBIENT,2,9400);
        g.hscanG70(0x16,new byte[7],9500);
        check(g.sample(Telemetry.AMBIENT,9500).ageMs==200,"wrong length and JSN units cannot refresh G70 ambient");
        g.hscanG70(0x16,hex("0b 2b 25 54 53 20 00 23"),9501);
        check(!g.sample(Telemetry.AMBIENT,9501).valid,"FATC checksum error clears ambient");
        for(int raw:new int[]{0,75,80,117,200,201,255}){
            byte[] fatc=hex("05 20 14 75 76 00 00 32");
            fatc[7]^=fatc[3]^raw;fatc[3]=(byte)raw;
            g.hscanG70(0x16,fatc,9600+raw);
            if(raw<=200)equal(g,Telemetry.AMBIENT,raw*.5f-40,9600+raw);
            else check(!g.sample(Telemetry.AMBIENT,9600+raw).valid,"outside temperature out of range");
        }
        g.hscanG70(0x16,new byte[8],9900);check(!g.sample(Telemetry.AMBIENT,9900).valid,"zero-filled FATC is not minus forty");
        g.hscanG70(0x16,hex("05 20 14 75 76 00 00 32"),9901);equal(g,Telemetry.AMBIENT,18.5f,9901);
        check(!g.sample(Telemetry.AMBIENT,9901+Telemetry.STALE_MS).valid,"G70 ambient expires");
        check(!Telemetry.noSource(0)&&!Telemetry.noSource(Telemetry.GEAR_SELECTOR)&&!Telemetry.noSource(Telemetry.BOOST)&&!Telemetry.noSource(1)&&!Telemetry.noSource(Telemetry.TPMS_FL)&&Telemetry.noSource(Telemetry.DRIVE_MODE)&&Telemetry.noSource(Telemetry.FUEL_LEVEL),"G70 offers only what it receives");
        // G70 body parts: nothing is mapped, so nothing opens; a row reads its part and goes shut with a silent feed.
        check(Telemetry.G70_BODY.length==0&&!Telemetry.g70Body(0x40),"no body bit is mapped until the car confirms one");
        g.hscanG70(0x40,hex("00 00 04 00 00 00 00 00"),10000);check(g.carBody(10000)==0,"an unmapped function opens nothing");
        Telemetry.G70_BODY=new int[][]{{Telemetry.BODY_DOOR_RL,0x40,2,0x04,0x04},{Telemetry.BODY_WINDOW_FR,0x41,0,0x03,0x00}};
        check(Telemetry.g70Body(0x40)&&Telemetry.g70Body(0x41)&&!Telemetry.g70Body(0x42),"only mapped functions are asked for");
        g.hscanG70(0x40,hex("00 00 04 00 00 00 00 00"),10000);check(g.carBody(10000)==1<<Telemetry.BODY_DOOR_RL,"a mapped bit opens its part");
        g.hscanG70(0x41,hex("fc"),10001);check(g.carBody(10001)==(1<<Telemetry.BODY_DOOR_RL|1<<Telemetry.BODY_WINDOW_FR),"a field can read open at zero, in a short frame");
        g.hscanG70(0x40,hex("00 00"),10002);check(g.carBody(10002)==(1<<Telemetry.BODY_DOOR_RL|1<<Telemetry.BODY_WINDOW_FR),"a frame too short for the byte changes nothing");
        g.hscanG70(0x40,hex("00 00 fb 00 00 00 00 00"),10003);check(g.carBody(10003)==1<<Telemetry.BODY_WINDOW_FR,"the cleared bit shuts it");
        check(g.carBody(11500)==1<<Telemetry.BODY_WINDOW_FR&&g.carBody(11501)==0,"a silent feed reads as shut after 1.5 s");
        g.hscanG70(0x40,hex("00 00 04 00 00 00 00 00"),12000);g.clear();check(g.carBody(12000)==0,"ignition reset shuts everything");
        Telemetry.G70_BODY=new int[][]{};
        check(!g.sample(Telemetry.AMBIENT,12000).seen,"ignition reset clears G70 ambient");
        com.github.shariest.g70.vehicle.VehicleProfile.active=com.github.shariest.g70.vehicle.VehicleProfile.VELOSTER_N;
        check(!Telemetry.noSource(1)&&Telemetry.noSource(Telemetry.GEAR_SELECTOR)&&!Telemetry.noSource(Telemetry.DRIVE_MODE),"Veloster N sources unchanged");
        System.out.println("PASS "+checks+" HSCAN model checks");
    }
    private static byte[] hex(String s){String[] p=s.split(" ");byte[] b=new byte[p.length];for(int i=0;i<p.length;i++)b[i]=(byte)Integer.parseInt(p[i],16);return b;}
}
