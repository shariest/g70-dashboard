package com.github.shariest.g70.vehicle;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Log;
import java.io.IOException;
import java.io.InputStream;

/** Shared dashboard artwork. These are fixed cutouts, independent of the interactive 3D model.
 * Only the small top view is needed by the floating service. UI thread only. */
public final class TpmsCar {
    private static final Paint FILTER=new Paint(Paint.FILTER_BITMAP_FLAG);
    private static final RectF dst=new RectF();
    private static Bitmap car,mini,side;
    // Genesis G70: a vector top view in the owner's paint instead of the Veloster N cutouts.
    private static final Paint VECTOR=new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final G70Silhouette g70=new G70Silhouette();
    private static int g70Paint;
    private static boolean g70(){return VehicleProfile.active==VehicleProfile.G70;}
    /** The factory paint the G70 is drawn in; 0 is Marble White. VehicleDash keeps the choice in the preferences. */
    public static void paint(int index){g70Paint=G70Silhouette.normalize(index);}
    public static int paint(){return g70Paint;}
    public static int nextPaint(){g70Paint=G70Silhouette.normalize(g70Paint+1);return g70Paint;}
    private TpmsCar(){}

    /** Called when a dashboard or floating view is created, never in the drawing loop. */
    public static void load(Context context){
        if(g70()||car!=null)return;   // the G70 is drawn, not loaded
        car=loadImage(context,"tyres/top.png");
        if(car!=null)mini=Bitmap.createScaledBitmap(car,40,80,true);
    }

    private static Bitmap loadImage(Context context,String path){
        try{
            InputStream in=context.getAssets().open(path);
            try{
                Bitmap result=BitmapFactory.decodeStream(in);
                if(result==null)throw new IOException("Invalid artwork");
                return result;
            }finally{in.close();}
        }catch(IOException e){Log.w("VehicleDash",path,e);return null;}
    }

    /** Only Apex needs the side view. Drop it when the page is closed. */
    public static void showSide(Context context,boolean needed){
        if(!needed||g70())side=null;   // no G70 side view: Apex falls back to the top view
        else if(side==null)side=loadImage(context,"tyres/side.png");
    }
    public static boolean hasSide(){return side!=null;}
    static void drawSide(Canvas c,float cx,float cy,float width){
        if(side==null||width<=0)return;
        float half=width*.5f,h=half*side.getHeight()/side.getWidth();
        dst.set(cx-half,cy-h,cx+half,cy+h);
        c.drawBitmap(side,null,dst,FILTER);
    }

    /** Render thread is the UI thread. If the asset is missing, leave the four readings in place. */
    public static void draw(Canvas c,float cx,float top,float height){
        if(g70()){if(height>0)g70.draw(c,VECTOR,g70Paint,cx-height*0.1975f,top,height*0.395f,height);return;}   // 1,850 x 4,685 mm
        Bitmap image=height<=96&&mini!=null?mini:car;
        if(image==null||height<=0)return;
        float half=height*.25f;
        dst.set(cx-half,top,cx+half,top+height);
        c.drawBitmap(image,null,dst,FILTER);
    }
}
