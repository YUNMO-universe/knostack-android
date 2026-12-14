package com.knostack.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;

public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        SharedPreferences sp = context.getSharedPreferences(ReminderScheduler.PREFS, Context.MODE_PRIVATE);
        if (!sp.getBoolean("rem_enabled", false)) return;

        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        NotificationChannel ch = new NotificationChannel("study_reminder",
                context.getString(R.string.channel_name), NotificationManager.IMPORTANCE_DEFAULT);
        ch.setDescription(context.getString(R.string.channel_desc));
        ch.enableVibration(true);
        nm.createNotificationChannel(ch);

        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(context, 42, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = new Notification.Builder(context, "study_reminder")
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(Color.parseColor("#1F5D4C"))
                .setContentTitle("今天的 5 分钟，开始吗？")
                .setContentText("3 张重点卡到期了，做完就结束。")
                .setStyle(new Notification.BigTextStyle()
                        .bigText("3 张重点卡到期了，做完就结束。打开知栈，今天的路径已经排好。"))
                .setContentIntent(pi)
                .setAutoCancel(true);
        nm.notify(1001, b.build());

        // 重设一次，保证第二天仍然触发
        ReminderScheduler.set(context, true, sp.getInt("rem_hour", 20), sp.getInt("rem_minute", 30));
    }
}
