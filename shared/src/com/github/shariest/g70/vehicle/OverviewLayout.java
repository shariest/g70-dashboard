package com.github.shariest.g70.vehicle;

/** Dashboard coordinates shared by the renderer and hit testing. The first five instruments share one fascia. */
public final class OverviewLayout {
    private static final int[] ORDER={7,8,0,9,10,1,2,29,14,13,15,16,17,11,12,18,22,26,25,27};
    /** Genesis G70: no calculated power / torque, battery SOC or TCS/ESC/ABS there, so its own readings take those
     *  cards: the rows move up and the last row holds the four tyres one by one and the lever. */
    private static final int[] G70_ORDER={7,8,0,9,10,1,2,29,14,13,17,11,12,26,27,18,19,20,21,Telemetry.GEAR_SELECTOR};
    private final int[] order=VehicleProfile.active==VehicleProfile.G70?G70_ORDER:ORDER;
    private static final int[][] MAIN={{12,60,188,158},{206,60,101,158},{313,60,280,158},
        {599,60,189,76},{599,142,189,76}};
    private final int[] styles=new int[Telemetry.LABELS.length];
    private static void check(int i){if(i<0||i>=Telemetry.LABELS.length)throw new IllegalArgumentException("overview signal");}
    public OverviewLayout(){
        java.util.Arrays.fill(styles,2);
        styles[0]=styles[9]=styles[10]=1; // start with the tachometer and both pedal bars visible
    }
    public int count(){return order.length;}
    public int signalAt(int slot){if(slot<0||slot>=order.length)throw new IllegalArgumentException("overview slot");return order[slot];}
    private int slot(int signal){check(signal);for(int i=0;i<order.length;i++)if(order[i]==signal)return i;throw new IllegalArgumentException("overview signal");}
    public int style(int signal){check(signal);return styles[signal];}
    public void style(int signal,int value){check(signal);if(value<0||value>2)throw new IllegalArgumentException("overview style");styles[signal]=value;}
    /** Number -> bar -> arc -> number; style IDs match the gauge renderer. */
    public boolean grouped(int signal){return signal==Telemetry.TPMS_FL&&order==ORDER||signal==Telemetry.TCS;}
    public void cycle(int signal){if(grouped(signal))return;style(signal,style(signal)==2?1:style(signal)==1?0:2);}
    public boolean headline(int signal){return slot(signal)<MAIN.length;}
    public float left(int signal){int n=slot(signal);return n<5?MAIN[n][0]:12+(n%5)*156;}
    public float top(int signal){int n=slot(signal);return n<5?MAIN[n][1]:226+(n/5-1)*84;}
    public float width(int signal){int n=slot(signal);return n<5?MAIN[n][2]:152;}
    public float height(int signal){int n=slot(signal);return n<5?MAIN[n][3]:78;}
    /** Inter-card gaps and the navigation/header are not touch targets. */
    public int hit(float x,float y){
        for(int signal:order){float l=left(signal),t=top(signal);if(x>=l&&x<l+width(signal)&&y>=t&&y<t+height(signal))return signal;}
        return -1;
    }
}
