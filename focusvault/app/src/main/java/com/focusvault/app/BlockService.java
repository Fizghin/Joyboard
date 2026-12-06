package com.focusvault.app;
import android.accessibilityservice.AccessibilityService; import android.view.accessibility.AccessibilityEvent; import android.content.*; import android.os.*;
public class BlockService extends AccessibilityService {
 final Handler h=new Handler(Looper.getMainLooper()); String current="";
 final Runnable tick=new Runnable(){public void run(){check();h.postDelayed(this,1000);}};
 @Override protected void onServiceConnected(){h.post(tick);}
 @Override public void onAccessibilityEvent(AccessibilityEvent e){if(e.getPackageName()!=null){current=e.getPackageName().toString();check();}}
 void check(){Store.settle(this); if(current.equals(getPackageName())||!Store.apps(this).contains(current)||(!Store.active(this)&&Store.p(this).getLong("pass",0)>System.currentTimeMillis()))return; if(current.startsWith("com.android.")||current.contains("dialer")||current.contains("emergency")||current.contains("launcher"))return;performGlobalAction(GLOBAL_ACTION_HOME); current=""; Intent i=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("blocked",true);try{startActivity(i);}catch(Exception ignored){}}
 @Override public void onInterrupt(){} @Override public void onDestroy(){h.removeCallbacks(tick);super.onDestroy();}
}