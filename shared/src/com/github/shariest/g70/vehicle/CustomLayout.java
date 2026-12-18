package com.github.shariest.g70.vehicle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Genesis G70 fork: a dashboard page described as text, sent from the G70 Capture phone app, stored and shown on the
 * CUSTOM page (커스텀).
 * UTF-8, at most MAX_BYTES. Coordinates use the 800x480 logical canvas; the tab bar covers y below 52.
 * <pre>
 * g70-dashboard 1
 * # comment
 * panel x= y= w= h= [r=]
 * text  x= y= size= [color=] [align=left|center|right] [bold=1] text=rest of the line
 * value x= y= size= signal= [dp=0..2] [sign=1] [unit=1] [color=] [align=] [bold=1]
 * bar   x= y= w= h= signal= [min= max=] [dir=right|up] [color=]
 * arc   cx= cy= r= width= signal= [min= max=] [start=] [sweep=] [segments=] [color=]
 * </pre>
 * signal is a Telemetry index; the G70 sends 0 rpm, 2 coolant, 7 speed, 8 gear, 9 accelerator, 10 brake pressure,
 * 11/12 lateral/longitudinal G, 13 steering, 14 outside temperature, 17 boost (bar), 26 battery, 27 steering speed and 30 lever (P R N D M),
 * every other index shows a dash. color is a Palette name, #rrggbb, or auto (coloured by meaning, the default for readings).
 * Everything is validated here; the renderer never sees an out-of-range item. */
public final class CustomLayout {
    public static final int MAX_BYTES=8192,MAX_ITEMS=80,MAX_TEXT=40;
    public static final int PANEL=0,TEXT=1,VALUE=2,BAR=3,ARC=4;
    /** Colour sentinel for "by meaning"; transparent black is never a useful paint. */
    public static final int AUTO=0;
    private static final String HEADER="g70-dashboard 1";
    private static final String[] TYPES={"panel","text","value","bar","arc"};
    private static final String[][] KEYS={
        {"x","y","w","h","r"},
        {"x","y","size","color","align","bold","text"},
        {"x","y","size","signal","dp","sign","unit","color","align","bold"},
        {"x","y","w","h","signal","min","max","dir","color"},
        {"cx","cy","r","width","signal","min","max","start","sweep","segments","color"}};
    private static final String[][] REQUIRED={
        {"x","y","w","h"},{"x","y","size","text"},{"x","y","size","signal"},{"x","y","w","h","signal"},{"cx","cy","r","width","signal"}};
    private static final Map<String,Integer> COLORS=new HashMap<String,Integer>();
    static{
        String[] names={"fg","mut","dim","accent","accent2","grn","lime","amb","red","vio","warn","crit","cold","brake","throttle"};
        int[] values={Palette.FG,Palette.MUT,Palette.DIM,Palette.ACCENT,Palette.ACCENT2,Palette.GRN,Palette.LIME,Palette.AMB,Palette.RED,
            Palette.VIO,Palette.WARN,Palette.CRIT,Palette.COLD,Palette.BRAKE,Palette.THROTTLE};
        for(int i=0;i<names.length;i++)COLORS.put(names[i],values[i]);
    }

    public static final class Item {
        public int type,signal,color,align,dp,segments;
        public float x,y,w,h,r,size,min,max,start=150,sweep=240;
        public boolean bold,sign,unit,up,range;
        public String text;
    }

    public final List<Item> items;
    private CustomLayout(List<Item> items){this.items=Collections.unmodifiableList(items);}

    /** @throws IllegalArgumentException naming the line and the problem */
    public static CustomLayout parse(String source){
        if(source==null)throw new IllegalArgumentException("empty layout");
        if(utf8Length(source)>MAX_BYTES)throw new IllegalArgumentException("layout larger than "+MAX_BYTES+" bytes");
        List<Item> items=new ArrayList<Item>();
        boolean header=false;
        String[] lines=source.split("\n",-1);
        for(int n=0;n<lines.length;n++){
            String line=lines[n].replace("\r","").trim();
            if(line.length()==0||line.startsWith("#"))continue;
            if(!header){if(!HEADER.equals(line))throw new IllegalArgumentException("line "+(n+1)+": expected \""+HEADER+"\"");header=true;continue;}
            if(items.size()==MAX_ITEMS)throw new IllegalArgumentException("more than "+MAX_ITEMS+" items");
            try{items.add(item(line));}
            catch(IllegalArgumentException bad){throw new IllegalArgumentException("line "+(n+1)+": "+bad.getMessage());}
        }
        if(!header)throw new IllegalArgumentException("missing \""+HEADER+"\"");
        if(items.isEmpty())throw new IllegalArgumentException("no items");
        return new CustomLayout(items);
    }

    private static int utf8Length(String s){
        int bytes=0;
        for(int i=0;i<s.length();i++){char c=s.charAt(i);bytes+=c<0x80?1:c<0x800?2:c>=0xd800&&c<=0xdfff?2:3;} // Each half of a surrogate pair counts 2 of its 4 bytes.
        return bytes;
    }

    private static Item item(String line){
        int space=line.indexOf(' ');
        String name=space<0?line:line.substring(0,space);
        int type=-1;
        for(int i=0;i<TYPES.length;i++)if(TYPES[i].equals(name))type=i;
        if(type<0)throw new IllegalArgumentException("unknown item \""+name+"\"");
        Map<String,String> values=new HashMap<String,String>();
        String rest=space<0?"":line.substring(space+1).trim();
        while(rest.length()>0){
            int equals=rest.indexOf('=');
            if(equals<=0)throw new IllegalArgumentException("expected key=value near \""+rest+"\"");
            String key=rest.substring(0,equals),value;
            if(key.equals("text")){value=rest.substring(equals+1);rest="";}
            else{int end=rest.indexOf(' ',equals);value=end<0?rest.substring(equals+1):rest.substring(equals+1,end);rest=end<0?"":rest.substring(end+1).trim();}
            if(!contains(KEYS[type],key))throw new IllegalArgumentException("unknown key \""+key+"\" for "+name);
            if(values.put(key,value)!=null)throw new IllegalArgumentException("repeated key \""+key+"\"");
        }
        for(String key:REQUIRED[type])if(!values.containsKey(key))throw new IllegalArgumentException(name+" needs "+key+"=");
        Item item=new Item();item.type=type;
        boolean reading=type==VALUE||type==BAR||type==ARC;
        if(type==ARC){
            item.x=number(values,"cx",0,800);item.y=number(values,"cy",52,480);item.r=number(values,"r",8,400);item.w=number(values,"width",1,80);
            if(values.containsKey("start"))item.start=number(values,"start",-360,360);
            if(values.containsKey("sweep"))item.sweep=number(values,"sweep",1,360);
            if(values.containsKey("segments"))item.segments=(int)number(values,"segments",0,120);
        }else{
            item.x=number(values,"x",0,800);item.y=number(values,"y",52,480);
            if(type==PANEL||type==BAR){
                item.w=number(values,"w",1,800);item.h=number(values,"h",1,428);
                if(item.x+item.w>800||item.y+item.h>480)throw new IllegalArgumentException("box leaves the 800x480 canvas");
                item.r=values.containsKey("r")?number(values,"r",0,60):type==BAR?3:8;
            }else item.size=number(values,"size",6,220);
        }
        if(reading){
            item.signal=(int)number(values,"signal",0,Telemetry.LABELS.length-1);
            if(values.containsKey("min")!=values.containsKey("max"))throw new IllegalArgumentException("min and max go together");
            if(values.containsKey("min")){
                item.min=number(values,"min",-100000,100000);item.max=number(values,"max",-100000,100000);item.range=true;
                if(item.min>=item.max)throw new IllegalArgumentException("min must be below max");
            }
        }
        if(values.containsKey("dp"))item.dp=(int)number(values,"dp",0,2);else item.dp=-1;
        item.sign=flag(values,"sign");item.unit=flag(values,"unit");item.bold=flag(values,"bold");
        String direction=values.get("dir");
        if(direction!=null){if(direction.equals("up"))item.up=true;else if(!direction.equals("right"))throw new IllegalArgumentException("dir is right or up");}
        String align=values.get("align");
        if(align!=null){item.align=align.equals("left")?0:align.equals("center")?1:align.equals("right")?2:-1;if(item.align<0)throw new IllegalArgumentException("align is left, center or right");}
        item.color=color(values.get("color"),reading);
        if(type==TEXT){
            item.text=values.get("text");
            if(item.text.length()==0||item.text.length()>MAX_TEXT)throw new IllegalArgumentException("text is 1.."+MAX_TEXT+" characters");
            for(int i=0;i<item.text.length();i++)if(Character.isISOControl(item.text.charAt(i)))throw new IllegalArgumentException("control character in text");
        }
        return item;
    }

    private static boolean contains(String[] keys,String key){for(String k:keys)if(k.equals(key))return true;return false;}

    private static float number(Map<String,String> values,String key,float lo,float hi){
        float v;
        try{v=Float.parseFloat(values.get(key));}catch(NumberFormatException bad){throw new IllegalArgumentException(key+" is not a number");}
        if(Float.isNaN(v)||v<lo||v>hi)throw new IllegalArgumentException(key+" must be "+trim(lo)+".."+trim(hi));
        return v;
    }
    private static String trim(float v){return v==(int)v?String.valueOf((int)v):String.valueOf(v);}

    private static boolean flag(Map<String,String> values,String key){
        String v=values.get(key);
        if(v==null||v.equals("0"))return false;
        if(v.equals("1"))return true;
        throw new IllegalArgumentException(key+" is 0 or 1");
    }

    private static int color(String value,boolean reading){
        if(value==null)return reading?AUTO:Palette.FG;
        if(value.equals("auto")){if(reading)return AUTO;throw new IllegalArgumentException("auto colour needs a signal");}
        Integer named=COLORS.get(value);
        if(named!=null)return named;
        if(value.matches("#[0-9a-fA-F]{6}"))return 0xff000000|Integer.parseInt(value.substring(1),16);
        throw new IllegalArgumentException("unknown colour \""+value+"\"");
    }
}
