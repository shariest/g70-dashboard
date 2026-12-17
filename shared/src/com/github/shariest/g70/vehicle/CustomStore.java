package com.github.shariest.g70.vehicle;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

/** The one saved CUSTOM dashboard: whatever the phone sent last, kept across restarts. */
public final class CustomStore {
    private static final String FILE="custom_dashboard.txt";
    private static volatile CustomLayout current;
    private static boolean loaded;
    private CustomStore(){}

    public static CustomLayout current(){return current;}

    /** Reads the saved layout once per process; a missing or damaged file leaves the tab empty. */
    public static synchronized void load(Context context){
        if(loaded)return;
        loaded=true;
        File file=new File(context.getFilesDir(),FILE);
        if(!file.isFile()||file.length()>CustomLayout.MAX_BYTES)return;
        try{
            byte[] bytes=new byte[(int)file.length()];
            FileInputStream in=new FileInputStream(file);
            try{int n=0;while(n<bytes.length){int r=in.read(bytes,n,bytes.length-n);if(r<0)throw new IOException("short read");n+=r;}}
            finally{in.close();}
            current=CustomLayout.parse(new String(bytes,"UTF-8"));
        }catch(IOException unreadable){
        }catch(IllegalArgumentException damaged){ }
    }

    /** Validates, saves and shows a layout. Nothing changes unless the whole text is valid and stored.
     * @throws IllegalArgumentException naming what is wrong with the layout */
    public static synchronized void install(Context context,String text)throws IOException{
        CustomLayout layout=CustomLayout.parse(text);
        File target=new File(context.getFilesDir(),FILE),temporary=new File(context.getFilesDir(),FILE+".tmp");
        FileOutputStream out=new FileOutputStream(temporary);
        try{out.write(text.getBytes("UTF-8"));out.getFD().sync();}finally{out.close();}
        if(!temporary.renameTo(target))throw new IOException("could not save the layout");
        current=layout;loaded=true;
    }
}
