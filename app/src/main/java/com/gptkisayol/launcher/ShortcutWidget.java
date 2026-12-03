package com.gptkisayol.launcher;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.widget.RemoteViews;
import org.json.*;
import java.util.*;
import java.text.Collator;

public final class ShortcutWidget extends AppWidgetProvider {
    static final String PREF="widgetSettings";
    static final String CONFIG="com.gptkisayol.launcher.WIDGET_CONFIG";
    static android.content.SharedPreferences settings(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
    static JSONArray entries(Context c)throws JSONException{return new JSONArray(c.getSharedPreferences("shortcuts",Context.MODE_PRIVATE).getString("entries","[]"));}
    static void refresh(Context c){
        try{
            AppWidgetManager m=AppWidgetManager.getInstance(c);
            for(int id:m.getAppWidgetIds(new ComponentName(c,ShortcutWidget.class))) update(c,m,id);
        }catch(Exception ignored){}
    }
    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){for(int id:ids)update(c,m,id);}
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options){update(c,m,id);}
    @Override public void onDeleted(Context c,int[] ids){android.content.SharedPreferences.Editor e=settings(c).edit();for(int id:ids)e.remove("mode_"+id).remove("folder_"+id);e.apply();}
    @Override public void onRestored(Context c,int[] oldIds,int[] newIds){
        android.content.SharedPreferences p=settings(c);android.content.SharedPreferences.Editor e=p.edit();
        for(int i=0;i<oldIds.length&&i<newIds.length;i++)e.putString("mode_"+newIds[i],p.getString("mode_"+oldIds[i],"fav")).putString("folder_"+newIds[i],p.getString("folder_"+oldIds[i],""));
        e.apply();
    }
    private static PendingIntent click(Context c,int widget,String item,Intent i){
        i.setData(new Uri.Builder().scheme("gptkisayol").authority("widget").appendPath(String.valueOf(widget)).appendPath(item).build());
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c,0,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    static void update(Context c,AppWidgetManager manager,int id){
        android.content.SharedPreferences p=settings(c);
        String mode=p.getString("mode_"+id,"fav"), folder=p.getString("folder_"+id,"");
        RemoteViews views=new RemoteViews(c.getPackageName(),R.layout.shortcut_widget);
        String title="GPT Kısayol", subtitle="Favoriler";
        if(mode.equals("recent"))subtitle="Son açılanlar";
        else if(mode.equals("all"))subtitle="Tüm kısayollar";
        else if(mode.equals("folder"))subtitle=folder.isEmpty()?"Klasörler":folder.substring(folder.lastIndexOf('/')+1);
        views.setTextViewText(R.id.widget_title,title);
        views.setTextViewText(R.id.widget_subtitle,subtitle);
        Intent app=new Intent(c,MainActivity.class);
        if(mode.equals("folder"))app.setAction("com.gptkisayol.launcher.FOLDER").putExtra("folder",folder);
        else app.setAction("com.gptkisayol.launcher.WIDGET_LIST").putExtra("filter",mode);
        views.setOnClickPendingIntent(R.id.widget_header,click(c,id,"header",app));
        Intent config=new Intent(c,WidgetConfigActivity.class).setAction(CONFIG).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id);
        views.setOnClickPendingIntent(R.id.widget_settings,click(c,id,"settings",config));
        views.removeAllViews(R.id.widget_items);
        Bundle options=manager.getAppWidgetOptions(id);
        int height=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,180);
        int count=Math.max(1,Math.min(10,(height-60)/44));
        ArrayList<JSONObject> list=new ArrayList<>();
        String error=null;
        try{
            JSONArray data=entries(c);
            for(int j=0;j<data.length();j++){
                JSONObject o=data.getJSONObject(j);
                if(LinkPolicy.validate(o.optString("url"))==null||o.optString("id").isEmpty())continue;
                String f=o.optString("folder");
                boolean match=mode.equals("all")||(mode.equals("fav")&&o.optBoolean("fav"))||(mode.equals("recent")&&o.optLong("last")>0)||(mode.equals("folder")&&(folder.isEmpty()||f.equals(folder)||f.startsWith(folder+"/")));
                if(match)list.add(o);
            }
            Collator col=Collator.getInstance(new Locale("tr","TR"));
            Comparator<JSONObject> alpha=(a,b)->col.compare(a.optString("name"),b.optString("name"));
            if(mode.equals("recent"))list.sort(Comparator.comparingLong((JSONObject x)->x.optLong("last")).reversed().thenComparing(alpha));
            else list.sort(Comparator.comparing((JSONObject x)->!x.optBoolean("fav")).thenComparing(alpha));
        }catch(Exception ex){error="Kayıtlar okunamadı";}
        if(list.isEmpty()||error!=null){
            RemoteViews empty=new RemoteViews(c.getPackageName(),R.layout.shortcut_widget_row);
            empty.setTextViewText(R.id.widget_icon,"＋");
            empty.setTextViewText(R.id.widget_name,error!=null?error:mode.equals("fav")?"Favori kısayol ekle":"Kısayolları aç");
            empty.setOnClickPendingIntent(R.id.widget_row,click(c,id,"empty",app));
            views.addView(R.id.widget_items,empty);
        }else{
            for(int j=0;j<Math.min(count,list.size());j++){
                JSONObject e=list.get(j);String symbol=e.optString("symbol");
                RemoteViews row=new RemoteViews(c.getPackageName(),R.layout.shortcut_widget_row);
                row.setTextViewText(R.id.widget_icon,symbol.isEmpty()?("project".equals(e.optString("kind"))?"▰":"◉"):symbol);
                row.setTextViewText(R.id.widget_name,e.optString("name"));
                Intent open=new Intent(c,MainActivity.class).setAction("com.gptkisayol.launcher.OPEN").putExtra("id",e.optString("id"));
                row.setOnClickPendingIntent(R.id.widget_row,click(c,id,"entry-"+e.optString("id"),open));
                views.addView(R.id.widget_items,row);
            }
        }
        views.setTextViewText(R.id.widget_count,list.size()>count?"+"+(list.size()-count)+" daha":list.size()+" kayıt");
        manager.updateAppWidget(id,views);
    }
}
