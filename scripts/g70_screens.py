#!/usr/bin/env python3
"""The README screenshots of the G70 pages (docs/images/g70), drawn on a PC by the real screen code.

Every page is fed the same moment of a drive in D, 4th gear, as G70 frames through Telemetry.hscanG70 (the layouts
checked on the car; the battery, outside air, oil and tyre frames are captured ones, the rest example values in the
same layouts). Five seconds of frames come first, so the session peaks and the boost trace fill. Java2D stands in for
android.graphics (tests/graphics_test_support.py): fonts and anti-aliasing differ a little from the head unit.
startup.png and in-car-performance.jpg are not made here.

    JAVA_HOME=<JDK 17> python3 scripts/g70_screens.py [--out docs/images/g70]
"""
import argparse
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tests"))
from test_performance_renderer import render  # noqa: E402

HARNESS = r'''import com.github.shariest.g70.vehicle.*;import com.github.shariest.g70.i18n.UiText;import android.graphics.Canvas;
public class PerformancePreview {
 static final Telemetry DATA=new Telemetry();static final DriveStats STATS=new DriveStats();
 static byte[] hex(String s){String[] p=s.split(" ");byte[] b=new byte[p.length];for(int i=0;i<p.length;i++)b[i]=(byte)Integer.parseInt(p[i],16);return b;}
 static byte[] at(int n,int... kv){byte[] b=new byte[n];for(int i=0;i<kv.length;i+=2)b[kv[i]]=(byte)kv[i+1];return b;}
 /** k: 0..1 through the five seconds before the shown moment. */
 static void frame(long now,float k){
  DATA.hscanG70(0x0b,at(8,2,0x90,3,0x2e),now);                   // 2,980 rpm (and the km/h unit)
  DATA.speed(87,now);
  DATA.hscanG70(0x0c,at(8,1,186,6,51),now);                       // coolant 91.5 °C, accelerator 19.9 %
  DATA.hscanG70(0x10,hex("00 00 b0 2f b4 00 56 64"),now);        // oil 95 °C (captured 2026-12-20)
  DATA.hscanG70(0x0e,at(8,2,110),now);                            // intake 34.5 °C
  DATA.hscanG70(0x16,hex("05 20 14 75 76 00 00 32"),now);        // outside 18.5 °C (captured)
  DATA.hscanG70(0x1f,hex("00 01 24 23 23 24"),now);              // tyres 36 / 35 / 35 / 36 psi (captured 2026-12-18)
  DATA.hscanG70(0x0d,hex("d8 53 00 8d 00 00 00 c5"),now);        // battery 14.1 V (captured 2026-12-16)
  DATA.hscanG70(0x13,at(8,4,Math.round(120+40*k)),now);           // manifold 120 → 160 kPa: boost up to 0.59 bar
  DATA.hscanG70(0x18,at(5,0,0xd3,1,0xff,2,10),now);               // steering 4.5° right, 40 °/s
  DATA.hscanG70(0x15,new byte[]{0x61,0x64,(byte)0x98,0,0,0,0,0},now);   // +0.10 G lateral, +0.20 G longitudinal, no brake
  DATA.hscanG70(0x1c,at(8,1,5),now);                              // lever in D
  DATA.hscanG70(0x1e,at(8,2,0x40),now);                           // 4th gear
  STATS.update(DATA.snapshot(now),now);
 }
 static void shoot(String out,String name,int page,long now,CustomLayout custom)throws Exception{
  PitRenderer r=new PitRenderer();r.setRecords(STATS);   // as VehicleDash: a gauge or graph layout only on its own page
  if(page==DashboardPage.GAUGES)r.setGaugeLayout(new GaugeLayout());
  if(custom!=null)r.setCustomLayout(custom);
  r.setPage(page);DashboardPage.setCurrent(page);r.setTabScroll(DashboardPage.reveal(page,0));
  r.setPerformancePage(page==DashboardPage.PERFORMANCE);
  boolean cluster=page==DashboardPage.F1;
  r.draw(new Canvas(800,480),800,480,cluster,DATA,now-1500,ShiftGuide.DEFAULT);   // the page's entry motion runs out first
  Canvas c=new Canvas(800,480);r.draw(c,800,480,cluster,DATA,now,ShiftGuide.DEFAULT);
  if(String.valueOf(c.texts).contains("—"))System.out.println("dash on "+name+": "+c.texts);
  c.write(out+"/"+name+".png");
 }
 public static void main(String[] args)throws Exception{
  VehicleProfile.active=VehicleProfile.G70;   // before any page class loads: the G70 layouts, no 내 차
  UiText.configure("ko","ko");
  for(int i=0;i<=50;i++)frame(i*100,i/50f);
  long now=5000;String out=args[0];
  shoot(out,"overview",DashboardPage.OVERVIEW,now,null);
  shoot(out,"f1",DashboardPage.F1,now,null);
  shoot(out,"gauges",DashboardPage.GAUGES,now,null);
  shoot(out,"performance",DashboardPage.PERFORMANCE,now,null);
  TpmsCar.paint(3);shoot(out,"performance-blue",DashboardPage.PERFORMANCE,now,null);TpmsCar.paint(0);
  shoot(out,"race",DashboardPage.RACE,now,null);
  shoot(out,"tacho",DashboardPage.TACHO,now,null);
  shoot(out,"retro",DashboardPage.RETRO,now,null);
  shoot(out,"apex",DashboardPage.APEX,now,null);
  shoot(out,"g70-apex",DashboardPage.G70_APEX,now,null);
  String sample=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(System.getProperty("g70.root"),"docs/design/custom-sample.txt")),"UTF-8");
  shoot(out,"g70-custom",DashboardPage.CUSTOM,now,CustomLayout.parse(sample));
  System.out.println("10 pages drawn");
 }
}'''


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", default=str(ROOT / "docs/images/g70"))
    print(render(parser.parse_args().out, HARNESS))


if __name__ == "__main__":
    main()
