package com.github.shariest.g70.vehicle;

/** Genesis G70 fork: the "carbon cockpit" colours of docs/design/apex-dashboard.html (Papaya preset), shared by the
 * G70 APEX and CUSTOM pages. A reading's colour follows what it means (rev zone, temperature, pedal, tyre state), not
 * which page shows it. */
final class Palette {
    static final int BG=0xff06070a,BG2=0xff0a0c11,TOP=0xff141823,PANEL=0xff0e1118,PANEL2=0xff141922,LINE=0xff232a36,LINE2=0xff2e3747;
    static final int TRACK=0xff161b24,OFF=0x12ffffff;
    static final int FG=0xfff4f7fc,MUT=0xff8a93a6,DIM=0xff545c6d;
    static final int GRN=0xff1ee861,LIME=0xffb6e400,AMB=0xffff8c1a,RED=0xffff2d2d,VIO=0xffb14bff,FLASH=0xffc86bff;
    static final int WARN=0xffffb020,CRIT=0xffff3b3b,COLD=0xff2aa7ff;
    static final int ACCENT=0xffff8000,ACCENT2=0xff0ce0ff,ACCENT_DARK=0xff48301b;
    static final int BRAKE=0xffff5050,BRAKE_DARK=0xff9c1322,THROTTLE=0xff2bf06a,THROTTLE_DARK=0xff0d8236;
    private Palette(){}

    /** Full scale of a rev-zone arc: the active car's redline (6,500 rpm on the G70). */
    static float redline(){return VehicleProfile.active.redline;}

    /** Rev-zone colour for a fraction of the redline. */
    static int zone(float f){return f<0.55f?GRN:f<0.72f?LIME:f<0.86f?AMB:f<0.95f?RED:VIO;}
    static int temp(float v,float cold,float hot){return v>=hot?CRIT:v>=hot-10?WARN:v<cold?COLD:FG;}
    /** Cluster-style tyre bands for psi: low, outside 30..38, or normal. */
    static int tyre(float psi){return psi<28?CRIT:psi>38||psi<30?WARN:GRN;}

    /** Colour for a valid reading's number. */
    static int value(int signal,float v){
        if(signal==0)return ACCENT2;
        if(signal==1)return temp(v,60,130);
        if(signal==2)return temp(v,70,112);
        if(signal>=Telemetry.TPMS_FL&&signal<=Telemetry.TPMS_RR)return tyre(v);
        if(signal>=Telemetry.TCS&&signal<=Telemetry.ABS)return v==1?AMB:MUT;
        if(signal==Telemetry.BAT_VOLTAGE)return v<12?CRIT:v<12.4f||v>15.2f?WARN:FG;
        if(signal==Telemetry.BOOST)return ACCENT;
        return FG;
    }

    /** Colour for a bar or arc filled to fraction f of its scale. */
    static int fill(int signal,float v,float f){
        if(signal==0)return zone(v/redline());
        if(signal==9)return THROTTLE;
        if(signal==10)return BRAKE;
        if(signal==1||signal==2||signal>=Telemetry.TPMS_FL&&signal<=Telemetry.TPMS_RR||signal==Telemetry.BAT_VOLTAGE){int c=value(signal,v);return c==FG?GRN:c;}
        if(signal==11||signal==12)return v>=0?GRN:RED;
        if(signal==Telemetry.STEERING||signal==Telemetry.STEERING_SPEED)return ACCENT2;
        return ACCENT;
    }
}
