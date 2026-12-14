package com.knostack.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        SharedPreferences sp = context.getSharedPreferences(ReminderScheduler.PREFS, Context.MODE_PRIVATE);
        if (sp.getBoolean("rem_enabled", false)) {
            ReminderScheduler.set(context, true, sp.getInt("rem_hour", 20), sp.getInt("rem_minute", 30));
        }
    }
}
