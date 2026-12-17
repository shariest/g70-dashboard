package com.github.shariest.g70.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Original top-view illustration of the 2018-2020 (pre-facelift, IK) Genesis G70 sedan, drawn from its
 * published proportions: 4,685 x 1,850 mm, 2,835 mm wheelbase, long hood, fastback cabin and short deck.
 * Pre-facelift cues: slim single-line headlamps and horizontal tail lamps wrapping onto the sides.
 * No photo, logo or OEM artwork. */
public final class G70Silhouette {
    private static final int TYRE=0xff05070a,SHEEN=0x26ffffff,GRILLE=0xff1b2130;
    /** 2019 Korean-market paints (export name, code). Screen approximations of the paint, not measured values. */
    // Order: Marble White (default), Racing Gray, Titanium Black, Royal Blue, Lapis Blue, Blazing Red.
    // Per paint: body, shaded shoulder, roof highlight, outline, glass, hood crease, headlamp, tail lamp.
    private static final int[][] PAINT={
        {0xffecede8,0xffb7babb,0xfff8f8f4,0xff3a4250,0xff131925,0x26000000,0xff9aa6b8,0xffd81e2b}, // Casablanca White pearl, YW6
        {0xffaeb9c4,0xff8792a0,0xffbec8d2,0xff2e3747,0xff131925,0x33000000,0xffe6eefa,0xffd81e2b}, // Siberian Ice, RGY: flat pale blue-grey
        {0xff17191e,0xff0b0c0f,0xff262a32,0xff4a5262,0xff2b3644,0x26ffffff,0xffe6eefa,0xffd81e2b}, // Victoria Black, T5K
        {0xff172a52,0xff0c1830,0xff223a6c,0xff3d4d70,0xff0b0f18,0x33000000,0xffe6eefa,0xffd81e2b}, // Adriatic Blue pearl: deep navy
        {0xff1f55ae,0xff123472,0xff2f6ccb,0xff1a2540,0xff0e1422,0x40000000,0xffe6eefa,0xffd81e2b}, // Mallorca Blue pearl, PS5: vivid
        {0xffa3141f,0xff690a12,0xffbd2430,0xff3a1218,0xff131925,0x40000000,0xffe6eefa,0xffff5a52}, // Havana Red pearl, Z5E
    };
    public static final int PAINTS=PAINT.length;
    public static final String[] NAME_KO={"마블 화이트","레이싱 그레이","타이타늄 블랙","로열 블루","라피스 블루","블레이징 레드"};
    public static final String[] NAME_EN={"Marble White","Racing Gray","Titanium Black","Royal Blue","Lapis Blue","Blazing Red"};
    /** The body colour of a paint (ARGB): the 3D car on 내 차 is painted with it. */
    public static int body(int paint){return PAINT[normalize(paint)][0];}
    static int normalize(int paint){return paint>=0&&paint<PAINT.length?paint:0;}
    // Right half of each symmetric shape, centre line to centre line; x across the body (0.5 = centre), y nose(0) to tail(1).
    private static final float[] BODY_OUTLINE={0.5f,0f, 0.70f,0.006f, 0.85f,0.022f, 0.93f,0.05f, 0.975f,0.10f, 0.995f,0.16f,
        0.995f,0.22f, 0.975f,0.29f, 0.962f,0.40f, 0.965f,0.56f, 0.985f,0.68f, 1f,0.75f, 1f,0.82f, 0.985f,0.90f,
        0.95f,0.955f, 0.86f,0.985f, 0.70f,0.997f, 0.5f,1f};
    private static final float[] WINDSHIELD={0.5f,0.35f, 0.85f,0.365f, 0.78f,0.475f, 0.5f,0.48f};
    private static final float[] ROOF_PANEL={0.5f,0.48f, 0.78f,0.475f, 0.75f,0.66f, 0.5f,0.665f};
    private static final float[] REAR_WINDOW={0.5f,0.665f, 0.75f,0.66f, 0.80f,0.79f, 0.5f,0.80f};
    private static final float[] SHARK_FIN={0.5f,0.618f, 0.522f,0.652f, 0.5f,0.666f};
    private static final float[] GRILLE_TOP={0.5f,0.003f, 0.62f,0.007f, 0.60f,0.019f, 0.5f,0.016f};
    // One side only; mirrored for the other.
    private static final float[] SIDE_GLASS={0.85f,0.37f, 0.868f,0.45f, 0.862f,0.62f, 0.815f,0.72f, 0.775f,0.66f, 0.78f,0.475f};
    private static final float[] HEADLAMP={0.68f,0.016f, 0.86f,0.03f, 0.95f,0.068f, 0.985f,0.125f, 0.965f,0.13f, 0.90f,0.085f, 0.78f,0.048f, 0.68f,0.03f};
    private static final float[] TAIL_LAMP={0.64f,0.997f, 0.82f,0.99f, 0.93f,0.966f, 0.975f,0.925f, 0.988f,0.89f,
        0.975f,0.89f, 0.962f,0.92f, 0.92f,0.952f, 0.81f,0.975f, 0.64f,0.982f};
    private static final float[] MIRROR={0.955f,0.372f, 1.065f,0.38f, 1.075f,0.398f, 1.06f,0.41f, 0.96f,0.412f};
    private static final float FRONT_AXLE=830/4685f,REAR_AXLE=(830+2835)/4685f;

    private final Path path=new Path();
    private float left,top,width,length,sx=1,sy=1;

    private float x(float u){return left+(0.5f+(u-0.5f)*sx)*width;}
    private float y(float v){return top+(0.5f+(v-0.5f)*sy)*length;}

    /** Draws the car inside left..left+width (mirrors and tyres overhang slightly) and top..top+length. */
    void draw(Canvas c,Paint p,int paint,float left,float top,float width,float length){
        this.left=left;this.top=top;this.width=width;this.length=length;
        int[] k=PAINT[normalize(paint)];final int BODY=k[0],SHADE=k[1],ROOF=k[2],EDGE=k[3],GLASS=k[4],CREASE=k[5],LAMP=k[6],TAIL=k[7];
        p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(TYRE);
        for(float axle:new float[]{FRONT_AXLE,REAR_AXLE})for(float side:new float[]{-0.07f,0.94f})
            c.drawRoundRect(new RectF(x(side),y(axle-0.065f),x(side+0.13f),y(axle+0.065f)),2,2,p);
        fill(c,p,BODY_OUTLINE,true,SHADE);
        sx=0.9f;sy=0.975f;fill(c,p,BODY_OUTLINE,true,BODY);sx=1;sy=1; // Shoulder highlight gives the body volume.
        fill(c,p,ROOF_PANEL,false,ROOF);
        fill(c,p,WINDSHIELD,false,GLASS);fill(c,p,REAR_WINDOW,false,GLASS);
        fill(c,p,SHARK_FIN,false,GLASS);fill(c,p,GRILLE_TOP,false,GRILLE);
        for(boolean mirrored:new boolean[]{false,true}){
            fillSide(c,p,SIDE_GLASS,mirrored,GLASS);
            fillSide(c,p,HEADLAMP,mirrored,LAMP);
            fillSide(c,p,TAIL_LAMP,mirrored,TAIL);
            fillSide(c,p,MIRROR,mirrored,BODY);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,width/60));p.setColor(EDGE);c.drawPath(path,p);p.setStyle(Paint.Style.FILL);
        }
        p.setColor(SHEEN);path.reset();path.moveTo(x(0.30f),y(0.37f));path.lineTo(x(0.44f),y(0.365f));path.lineTo(x(0.37f),y(0.465f));path.lineTo(x(0.26f),y(0.465f));path.close();c.drawPath(path,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,width/60));
        // Hood character lines converge towards the grille; the trunk ends in a lip spoiler.
        p.setColor(CREASE);c.drawLine(x(0.37f),y(0.335f),x(0.44f),y(0.035f),p);c.drawLine(x(0.63f),y(0.335f),x(0.56f),y(0.035f),p);
        p.setColor(EDGE);c.drawLine(x(0.24f),y(0.958f),x(0.5f),y(0.968f),p);c.drawLine(x(0.5f),y(0.968f),x(0.76f),y(0.958f),p);
        outline(BODY_OUTLINE,true);c.drawPath(path,p);
        p.setStyle(Paint.Style.FILL);
    }

    private void fill(Canvas c,Paint p,float[] half,boolean smooth,int color){outline(half,smooth);p.setColor(color);c.drawPath(path,p);}

    private void fillSide(Canvas c,Paint p,float[] shape,boolean mirrored,int color){
        path.reset();
        for(int i=0;i<shape.length;i+=2){float u=mirrored?1-shape[i]:shape[i];if(i==0)path.moveTo(x(u),y(shape[i+1]));else path.lineTo(x(u),y(shape[i+1]));}
        path.close();p.setColor(color);c.drawPath(path,p);
    }

    /** Mirrors a right half into a closed outline; smooth outlines pass through every point (Catmull-Rom). */
    private void outline(float[] half,boolean smooth){
        int n=half.length/2,count=2*n-2;
        float[] px=new float[count],py=new float[count];
        for(int i=0;i<n;i++){px[i]=half[2*i];py[i]=half[2*i+1];}
        for(int i=1;i<n-1;i++){px[n-1+i]=1-half[2*(n-1-i)];py[n-1+i]=half[2*(n-1-i)+1];}
        path.reset();path.moveTo(x(px[0]),y(py[0]));
        for(int i=0;i<count;i++){
            int a=(i-1+count)%count,b=i,d=(i+1)%count,e=(i+2)%count;
            if(!smooth){path.lineTo(x(px[d]),y(py[d]));continue;}
            for(int step=1;step<=6;step++){
                float t=step/6f,t2=t*t,t3=t2*t;
                float u=0.5f*(2*px[b]+(-px[a]+px[d])*t+(2*px[a]-5*px[b]+4*px[d]-px[e])*t2+(-px[a]+3*px[b]-3*px[d]+px[e])*t3);
                float v=0.5f*(2*py[b]+(-py[a]+py[d])*t+(2*py[a]-5*py[b]+4*py[d]-py[e])*t2+(-py[a]+3*py[b]-3*py[d]+py[e])*t3);
                path.lineTo(x(u),y(v));
            }
        }
        path.close();
    }
}
