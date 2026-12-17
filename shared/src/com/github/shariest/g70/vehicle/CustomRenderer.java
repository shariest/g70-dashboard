package com.github.shariest.g70.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import java.util.Locale;

/** Genesis G70 fork: draws a validated CustomLayout (the CUSTOM page) from received Telemetry only; a missing reading
 * is a dash or an empty track. */
final class CustomRenderer {
    private static final Paint.Align[] ALIGN={Paint.Align.LEFT,Paint.Align.CENTER,Paint.Align.RIGHT};
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);

    private static boolean ok(Telemetry.Sample s){return s!=null&&s.valid&&!Float.isNaN(s.value)&&!Float.isInfinite(s.value);}

    /** Draws the page body below the header on the 800x480 canvas. */
    void draw(Canvas c,CustomLayout layout,Telemetry.Sample[] samples,VehicleProfile prof){
        int save=c.save();c.clipRect(0,52,800,480);
        for(CustomLayout.Item i:layout.items){
            p.setShader(null);p.setStyle(Paint.Style.FILL);
            if(i.type==CustomLayout.PANEL){
                RectF box=new RectF(i.x,i.y,i.x+i.w,i.y+i.h);
                p.setColor(Palette.PANEL);c.drawRoundRect(box,i.r,i.r,p);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(Palette.LINE);c.drawRoundRect(box,i.r,i.r,p);
                continue;
            }
            if(i.type==CustomLayout.TEXT){text(c,i,i.text,i.color);continue;}
            Telemetry.Sample s=i.signal<samples.length?samples[i.signal]:null;
            boolean ok=ok(s);
            float v=ok?Telemetry.displayValue(i.signal,s.value):0;
            if(i.type==CustomLayout.VALUE){
                if(i.signal==8){   // the gear box: P, R and N from the lever, like the other pages
                    Telemetry.Sample lever=Telemetry.GEAR_SELECTOR<samples.length?samples[Telemetry.GEAR_SELECTOR]:null;
                    String gear=Telemetry.gearText(ok?s.value:Float.NaN,ok(lever)?lever.value:Float.NaN,prof);
                    text(c,i,gear,i.color!=CustomLayout.AUTO?i.color:gear.equals("—")?Palette.MUT:Palette.FG);
                    continue;
                }
                text(c,i,ok?format(i,s.value,v):"—",i.color!=CustomLayout.AUTO?i.color:ok?Palette.value(i.signal,v):Palette.MUT);
                continue;
            }
            String unit=Telemetry.UNITS[i.signal];
            float lo=i.range?i.min:GaugeRenderer.min(i.signal,unit),hi=i.range?i.max:GaugeRenderer.max(i.signal,unit);
            float f=ok?Math.max(0,Math.min(1,(v-lo)/(hi-lo))):0;
            int color=i.color!=CustomLayout.AUTO?i.color:Palette.fill(i.signal,v,f);
            if(i.type==CustomLayout.BAR){
                p.setColor(Palette.TRACK);c.drawRoundRect(new RectF(i.x,i.y,i.x+i.w,i.y+i.h),i.r,i.r,p);
                if(f>0){
                    p.setColor(color);
                    c.drawRoundRect(i.up?new RectF(i.x,i.y+i.h*(1-f),i.x+i.w,i.y+i.h):new RectF(i.x,i.y,i.x+i.w*f,i.y+i.h),i.r,i.r,p);
                }
                continue;
            }
            RectF bounds=new RectF(i.x-i.r,i.y-i.r,i.x+i.r,i.y+i.r);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(i.w);
            if(i.segments>0){
                float gap=Math.min(0.5f,i.sweep/i.segments/4);
                for(int n=0;n<i.segments;n++){
                    float f0=n/(float)i.segments;
                    // RPM segments keep their own rev-zone colour, like the G70 APEX arc.
                    p.setColor(f0>=f||!ok?Palette.OFF:i.color==CustomLayout.AUTO&&i.signal==0?Palette.zone((lo+(hi-lo)*f0)/Palette.redline()):color);
                    c.drawArc(bounds,i.start+i.sweep*f0,i.sweep/i.segments-gap,false,p);
                }
            }else{
                p.setColor(Palette.TRACK);c.drawArc(bounds,i.start,i.sweep,false,p);
                if(f>0){p.setColor(color);c.drawArc(bounds,i.start,i.sweep*f,false,p);}
            }
        }
        p.setStyle(Paint.Style.FILL);
        c.restoreToCount(save);
    }

    private void text(Canvas c,CustomLayout.Item i,String value,int color){
        p.setColor(color);p.setTextAlign(ALIGN[i.align]);p.setTextSize(i.size);
        p.setTypeface(i.bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);c.drawText(value,i.x,i.y,p);
    }

    private static String format(CustomLayout.Item i,float raw,float shown){
        String named=Telemetry.label(i.signal,raw);   // ON/OFF, P R N D M and other enumerated readings
        if(named!=null)return named;
        String u=Telemetry.UNITS[i.signal];
        int dp=i.dp>=0?i.dp:"G".equals(u)?2:"rpm".equals(u)||"km/h".equals(u)||"psi".equals(u)||"kPa".equals(u)||"°/s".equals(u)?0:1;
        if(Math.abs(shown)<0.5f/(dp==0?1:dp==1?10:100))shown=0;   // no "-0.00"
        String number=String.format(Locale.US,(i.sign?"%+.":"%.")+dp+"f",shown);
        return i.unit&&u.length()>0?number+" "+u:number;
    }
}
