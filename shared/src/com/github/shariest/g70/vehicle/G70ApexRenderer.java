package com.github.shariest.g70.vehicle;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import java.util.Locale;

/** Genesis G70 fork: the G70 APEX page, a native port of docs/design/apex-dashboard.html (Papaya preset) drawn from
 * received Telemetry only. Brake pressure (bar) and accelerator bars at the sides, a segmented rev arc with the gear in
 * the middle, speed and longitudinal G on the left, boost and steering on the right, tyres, coolant, intake and battery
 * in the footer. Differences from the web mock: real brake pressure instead of an estimate, accelerometer G, and boost in
 * kPa as manifold pressure above one standard atmosphere (Telemetry.BOOST is in bar; no barometric pressure is received). Readings the G70 does not send
 * (tyres, intake temperature) show a dash. Separate from the original project's 에이펙스 page (ApexCluster). */
final class G70ApexRenderer {
    private static final int FG=Palette.FG,MUT=Palette.MUT,DIM=Palette.DIM,LINE=Palette.LINE,LINE2=Palette.LINE2,PANEL=Palette.PANEL,TRACK=Palette.BG2;
    private static final int GRN=Palette.GRN,RED=Palette.RED,ACCENT=Palette.ACCENT,ACCENT2=Palette.ACCENT2;
    /** Full scale of the boost bar, in kPa. */
    private static final float BOOST_SCALE=150;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private Telemetry.Sample[] s;

    private boolean ok(int i){return i<s.length&&s[i]!=null&&s[i].valid&&!Float.isNaN(s[i].value)&&!Float.isInfinite(s[i].value);}
    private float num(int i){return Telemetry.displayValue(i,s[i].value);}
    private float v(int i){return ok(i)?num(i):Float.NaN;}
    private String fmt(int i,String format){return ok(i)?String.format(Locale.US,format,num(i)):"—";}
    private static float clamp(float v){return Math.max(0,Math.min(1,v));}

    private void text(Canvas c,String t,float x,float y,float size,int color,Paint.Align align,boolean bold){
        p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTextAlign(align);p.setTextSize(size);
        p.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);c.drawText(t,x,y,p);
    }
    private void round(Canvas c,float l,float t,float r,float b,float radius,int fill,int edge){
        p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(fill);c.drawRoundRect(new RectF(l,t,r,b),radius,radius,p);
        if(edge!=0){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(edge);c.drawRoundRect(new RectF(l,t,r,b),radius,radius,p);p.setStyle(Paint.Style.FILL);}
    }

    /** Draws the page body below the header on the 800x480 canvas. */
    void draw(Canvas c,Telemetry.Sample[] samples,long now,int shiftRpm,VehicleProfile prof){
        s=samples;
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0,52,0,480,0xff141823,0xff06070a,Shader.TileMode.CLAMP));c.drawRect(0,52,800,480,p);p.setShader(null);
        pedal(c,14,"BRAKE",ok(10)?clamp(num(10)/100):0,fmt(10,"%.0f"),"bar",Palette.BRAKE,Palette.BRAKE_DARK);
        pedal(c,730,"ACCEL",ok(9)?clamp(num(9)/100):0,ok(9)?String.format(Locale.US,"%.0f%%",num(9)):"—","",Palette.THROTTLE,Palette.THROTTLE_DARK);
        float rpm=ok(0)?num(0):0;
        tach(c,rpm,shiftRpm,prof.redline,rpm>=shiftRpm&&(now/110)%2==0);
        String gear=Telemetry.gearText(v(8),v(Telemetry.GEAR_SELECTOR),prof);
        boolean idle=gear.equals("N")||gear.equals("P")||gear.equals("—");
        text(c,gear,400,262,112,idle?MUT:FG,Paint.Align.CENTER,true);
        text(c,fmt(0,"%.0f"),400,302,30,ACCENT2,Paint.Align.CENTER,true);
        text(c,"RPM",400,320,11,DIM,Paint.Align.CENTER,false);
        // Left pod: speed and longitudinal G.
        text(c,fmt(7,"%.0f"),92,206,74,FG,Paint.Align.LEFT,true);
        text(c,"KM/H",96,230,13,DIM,Paint.Align.LEFT,false);
        float g=ok(12)&&Math.abs(num(12))>=0.005f?num(12):0;   // no "-0.00" at rest
        text(c,"G",96,262,12,DIM,Paint.Align.LEFT,false);
        text(c,ok(12)?String.format(Locale.US,"%+.2f g",g):"—",116,264,22,!ok(12)?MUT:g>0.05f?GRN:g<-0.05f?RED:MUT,Paint.Align.LEFT,true);
        // Right pod: boost and steering.
        text(c,ok(Telemetry.BOOST)?String.format(Locale.US,"%.0f",num(Telemetry.BOOST)*100):"—",708,206,74,ACCENT,Paint.Align.RIGHT,true);
        text(c,"BOOST KPA",704,230,13,DIM,Paint.Align.RIGHT,false);
        round(c,558,240,708,246,3,TRACK,LINE);
        if(ok(Telemetry.BOOST)){
            float w=150*clamp(num(Telemetry.BOOST)*100/BOOST_SCALE);
            p.setShader(new LinearGradient(558,0,708,0,ACCENT,ACCENT2,Shader.TileMode.CLAMP));c.drawRect(558,241,558+w,245,p);p.setShader(null);
        }
        text(c,"STEER",612,272,12,DIM,Paint.Align.RIGHT,false);
        text(c,ok(Telemetry.STEERING)?String.format(Locale.US,"%+.0f°",num(Telemetry.STEERING)):"—",708,274,22,FG,Paint.Align.RIGHT,true);
        footer(c);
    }

    private void pedal(Canvas c,float x,String label,float fraction,String value,String unit,int top,int bottom){
        float cx=x+28,l=cx-17,r=cx+17,t=88,b=408;
        text(c,label,cx,76,11,MUT,Paint.Align.CENTER,false);
        round(c,l,t,r,b,11,TRACK,LINE);
        p.setColor(0x10ffffff);p.setStrokeWidth(1);
        for(int i=1;i<10;i++){float y=b-(b-t)*i/10f;c.drawLine(l+2,y,r-2,y,p);}
        if(fraction>0){
            float y=b-(b-t)*fraction;
            p.setShader(new LinearGradient(0,y,0,b,top,bottom,Shader.TileMode.CLAMP));p.setStyle(Paint.Style.FILL);
            c.drawRoundRect(new RectF(l+1,y,r-1,b-1),9,9,p);p.setShader(null);
        }
        text(c,value,cx,436,20,FG,Paint.Align.CENTER,true);
        if(unit.length()>0)text(c,unit,cx,452,10,DIM,Paint.Align.CENTER,false);
    }

    /** Segmented rev arc, full scale at the redline, with a tick at the shift point; flashes at the shift point. */
    private void tach(Canvas c,float rpm,int shiftRpm,float redline,boolean flash){
        final float cx=400,cy=222,radius=140,width=22,start=140.4f,span=259.2f;final int segments=56;
        RectF bounds=new RectF(cx-radius,cy-radius,cx+radius,cy+radius);
        float fraction=clamp(rpm/redline);
        p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);
        for(int i=0;i<segments;i++){
            float f0=i/(float)segments;
            p.setColor(flash?Palette.FLASH:f0<fraction?Palette.zone(f0):0x0fffffff);
            c.drawArc(bounds,start+span*f0,span/segments-0.25f,false,p);
        }
        double a=Math.toRadians(start+span*clamp(shiftRpm/redline));
        p.setStrokeWidth(2.5f);p.setColor(0xa6ffffff);
        c.drawLine(cx+(float)Math.cos(a)*(radius-width),cy+(float)Math.sin(a)*(radius-width),cx+(float)Math.cos(a)*(radius+width*0.65f),cy+(float)Math.sin(a)*(radius+width*0.65f),p);
        p.setStyle(Paint.Style.FILL);
    }

    private void footer(Canvas c){
        round(c,84,392,252,464,11,PANEL,LINE);
        String[] names={"FL","FR","RL","RR"};
        for(int i=0;i<4;i++){
            int signal=Telemetry.TPMS_FL+i;float x=94+(i%2)*80,y=400+(i/2)*32;
            float psi=ok(signal)?num(signal):-1;
            int edge=psi<0?LINE2:Palette.tyre(psi);
            round(c,x,y,x+3,y+24,1,edge,0);
            text(c,names[i],x+10,y+17,10,DIM,Paint.Align.LEFT,false);
            text(c,psi<0?"—":String.format(Locale.US,"%.0f",psi),x+66,y+19,18,FG,Paint.Align.RIGHT,true);
        }
        stat(c,272,"COOLANT",fmt(2,"%.0f°"),ok(2)?Palette.value(2,num(2)):FG);
        stat(c,372,"INTAKE",fmt(Telemetry.INTAKE,"%.0f°"),FG);
        stat(c,462,"BATTERY",fmt(Telemetry.BAT_VOLTAGE,"%.1f V"),ok(Telemetry.BAT_VOLTAGE)?Palette.value(Telemetry.BAT_VOLTAGE,num(Telemetry.BAT_VOLTAGE)):FG);
        boolean live=ok(0);
        round(c,612,414,708,442,14,0,LINE);
        p.setColor(live?GRN:DIM);c.drawCircle(630,428,4,p);
        text(c,live?"LIVE":"NO DATA",640,433,12,live?FG:DIM,Paint.Align.LEFT,true);
    }

    private void stat(Canvas c,float x,String label,String value,int color){
        text(c,label,x,420,11,DIM,Paint.Align.LEFT,false);
        text(c,value,x,446,21,color,Paint.Align.LEFT,true);
    }
}
