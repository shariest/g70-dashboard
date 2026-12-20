package com.github.shariest.g70.dashboard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** After boot: the floating window (if switched on) comes back without opening the dashboard first. */
public final class BootReceiver extends BroadcastReceiver {
    /** Brings the floating window back (if it is switched on) without opening the dashboard: after an update over adb while driving,
     *  `adb shell am broadcast -a com.github.shariest.g70.dashboard.FLOAT_START`. Starts nothing that the setting has not already switched on. */
    static final String FLOAT_START="com.github.shariest.g70.dashboard.FLOAT_START";
    public void onReceive(Context context,Intent intent){
        if(intent!=null&&(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())||
            Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction()))){
            WebSession.ensure(context);
            Ota.verifyRestart(context);
        }
        // Genesis G70 fork: raw capture export for the phone app, and the dashboard opens by itself after boot.
        if(intent!=null&&(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())||Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())))
            context.startService(new Intent(context,BtExportService.class));
        if(intent!=null&&Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
            &&com.github.shariest.g70.vehicle.VehicleProfile.active==com.github.shariest.g70.vehicle.VehicleProfile.G70)
            context.startActivity(new Intent(context,DashboardActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        if(intent!=null&&FLOAT_START.equals(intent.getAction())&&intent.getBooleanExtra("reset_cells",false)){   // --ez reset_cells true: every cell back to 자동
            android.content.SharedPreferences.Editor e=context.getSharedPreferences("pit_vehicle_ui",0).edit();
            for(int k=0;k<com.github.shariest.g70.vehicle.FloatPanel.MAX_CELLS;k++)e.putInt("float_cell_"+k,-1);e.commit();}
        if(intent!=null&&(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())||FLOAT_START.equals(intent.getAction())))FloatService.startIfOn(context);
    }
}
