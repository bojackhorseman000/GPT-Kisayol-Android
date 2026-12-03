package com.gptkisayol.launcher;

import android.app.Activity;
import android.appwidget.*;
import android.content.*;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.util.*;

public final class WidgetConfigActivity extends Activity {
    private int widgetId=AppWidgetManager.INVALID_APPWIDGET_ID;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        setResult(RESULT_CANCELED);
        widgetId=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
        if(widgetId==AppWidgetManager.INVALID_APPWIDGET_ID){finish();return;}
        AppWidgetManager manager=AppWidgetManager.getInstance(this);
        AppWidgetProviderInfo info=manager.getAppWidgetInfo(widgetId);
        if(info==null||!new ComponentName(this,ShortcutWidget.class).equals(info.provider)){finish();return;}
        android.content.SharedPreferences p=ShortcutWidget.settings(this);
        int pad=(int)(20*getResources().getDisplayMetrics().density);
        ScrollView scroll=new ScrollView(this);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(pad,pad,pad,pad);scroll.addView(body);setContentView(scroll);
        TextView title=new TextView(this);title.setText("GPT Kısayol widget'ı");title.setTextSize(24);title.setPadding(0,0,0,pad);body.addView(title);
        TextView desc=new TextView(this);desc.setText("Ana ekranda hangi kısayollar gösterilsin? Her widget için farklı bir görünüm seçebilirsin.");desc.setPadding(0,0,0,pad);body.addView(desc);
        String[] keys={"fav","recent","all","folder"},labels={"Favoriler","Son açılanlar","Tüm kısayollar","Seçili klasör ve alt klasörler"};
        RadioGroup group=new RadioGroup(this);group.setOrientation(RadioGroup.VERTICAL);int selected=0;final int[] radioIds=new int[keys.length];
        for(int i=0;i<keys.length;i++){RadioButton b=new RadioButton(this);radioIds[i]=View.generateViewId();b.setId(radioIds[i]);b.setText(labels[i]);b.setMinHeight((int)(48*getResources().getDisplayMetrics().density));group.addView(b);if(keys[i].equals(p.getString("mode_"+widgetId,"fav")))selected=i;}
        body.addView(group);
        TreeSet<String> folders=new TreeSet<>(java.text.Collator.getInstance(new Locale("tr","TR")));
        try{JSONArray a=ShortcutWidget.entries(this);for(int i=0;i<a.length();i++){String f=a.getJSONObject(i).optString("folder");while(!f.isEmpty()){folders.add(f);int slash=f.lastIndexOf('/');f=slash<0?"":f.substring(0,slash);}}}catch(Exception ignored){}
        String savedFolder=p.getString("folder_"+widgetId,"");if(!savedFolder.isEmpty())folders.add(savedFolder);
        ArrayList<String> paths=new ArrayList<>();paths.add("");paths.addAll(folders);ArrayList<String> names=new ArrayList<>(paths);names.set(0,"Tüm klasörler");
        Spinner spinner=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names);spinner.setAdapter(adapter);spinner.setSelection(Math.max(0,paths.indexOf(savedFolder)));body.addView(spinner);
        group.setOnCheckedChangeListener((g,id)->spinner.setVisibility(id==radioIds[3]?View.VISIBLE:View.GONE));group.check(radioIds[selected]);spinner.setVisibility(selected==3?View.VISIBLE:View.GONE);
        TextView note=new TextView(this);note.setText("Widget, bu cihazdaki kayıtları gösterir. Uygulamada senkronizasyon tamamlandığında otomatik güncellenir. Ana ekranda widget boyutunu değiştirebilirsin.");note.setPadding(0,pad,0,pad);body.addView(note);
        Button save=new Button(this);save.setText("Widget'ı kaydet");body.addView(save);
        save.setOnClickListener(v->{int checked=group.getCheckedRadioButtonId();int index=-1;for(int j=0;j<radioIds.length;j++){if(radioIds[j]==checked){index=j;break;}}if(index<0)return;
            p.edit().putString("mode_"+widgetId,keys[index]).putString("folder_"+widgetId,paths.get(spinner.getSelectedItemPosition())).apply();
            ShortcutWidget.update(this,manager,widgetId);
            setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widgetId));finish();
        });
    }
}
