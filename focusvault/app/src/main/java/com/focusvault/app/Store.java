package com.focusvault.app;
import android.content.*; import java.util.*;
final class Store {
 static android.content.SharedPreferences p(Context c){return c.getSharedPreferences("vault",0);}
 static synchronized void settle(Context c){var p=p(c); long end=p.getLong("end",0); if(end>0&&System.currentTimeMillis()>=end){int n=p.getInt("minutes",0); p.edit().putLong("end",0).putInt("balance",p.getInt("balance",0)+n).putString("history","+"+n+"  Focus completed\n"+p.getString("history","")).apply();}}
 static boolean active(Context c){settle(c);return p(c).getLong("end",0)>System.currentTimeMillis();}
 static void start(Context c,int n){p(c).edit().putInt("minutes",n).putLong("end",System.currentTimeMillis()+n*60000L).apply();}
 static void cancel(Context c){p(c).edit().putLong("end",0).apply();}
 static Set<String> apps(Context c){return new HashSet<>(p(c).getStringSet("apps",Collections.emptySet()));}
 static synchronized boolean spend(Context c,int n){settle(c);var p=p(c); if(active(c)||p.getInt("balance",0)<n)return false; p.edit().putInt("balance",p.getInt("balance",0)-n).putLong("pass",Math.max(System.currentTimeMillis(),p.getLong("pass",0))+n*60000L).putString("history","−"+n+"  App access\n"+p.getString("history","")).apply();return true;}
}