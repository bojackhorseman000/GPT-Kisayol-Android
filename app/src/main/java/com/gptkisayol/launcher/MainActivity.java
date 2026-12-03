package com.gptkisayol.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class MainActivity extends Activity {
    private static final String OPEN = "com.gptkisayol.launcher.OPEN", FOLDER = "com.gptkisayol.launcher.FOLDER";
    private static final int EXPORT = 101, IMPORT = 102;
    private static final Locale TR = new Locale("tr", "TR");
    private final ArrayList<Entry> entries = new ArrayList<>();
    private SharedPreferences prefs;
    private LinearLayout root, rows, filters;
    private EditText search;
    private TextView summary, folderBar;
    private String filter = "all", folder = "";
    private int bg, surface, text, muted, accent, line, ink;
    private boolean storageReadable = true;
    private JSONObject syncState = new JSONObject();
    private CloudSync.Config syncConfig;
    private String syncDevice;
    private boolean syncBusy, foreground, syncPending, destroyed;
    private int syncEpoch;
    private String syncStatus = "Senkronizasyon kapalı";
    private TextView syncLabel;
    private final android.os.Handler syncHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final java.util.concurrent.ExecutorService syncWorker = java.util.concurrent.Executors.newSingleThreadExecutor();
    private final Runnable syncTick = () -> { if(foreground) startSync(false); };

    private static final class Entry {
        String id = UUID.randomUUID().toString(), name, url, kind, folder, symbol;
        boolean fav; long last;
        JSONObject json() throws JSONException {
            return new JSONObject().put("id",id).put("name",name).put("url",url).put("kind",kind)
                    .put("folder",folder).put("symbol",symbol).put("fav",fav).put("last",last);
        }
        static Entry read(JSONObject o, boolean keepId) throws JSONException {
            Entry e = new Entry();
            if (keepId) { String id = o.optString("id"); if (!id.isEmpty()) e.id = id; }
            e.name = o.getString("name").trim(); e.url = LinkPolicy.validate(o.getString("url"));
            if (e.name.isEmpty() || e.name.length()>150 || e.url == null) throw new JSONException("Geçersiz kayıt");
            e.kind = "project".equals(o.optString("kind")) ? "project" : "chat";
            e.folder = LinkPolicy.normalizeFolder(o.optString("folder", ""));
            if (e.folder.length()>100) throw new JSONException("Klasör adı çok uzun");
            e.symbol = o.optString("symbol", ""); if(e.symbol.length()>12) e.symbol="";
            e.fav = o.optBoolean("fav"); e.last = Math.max(0,o.optLong("last"));
            return e;
        }
    }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("shortcuts",MODE_PRIVATE);
        load(); initSync(); colors();
        if(saved!=null){ filter=saved.getString("filter","all"); folder=saved.getString("folder",""); }
        build(); if(saved!=null) search.setText(saved.getString("search",""));
        if(!storageReadable) new AlertDialog.Builder(this).setTitle("Yerel kayıt okunamadı")
                .setMessage("Mevcut kayıtların üzerine yazılmayacak. Yedekten geri yükleyebilirsin.").setPositiveButton("Tamam",null).show();
        if(saved==null) handle(getIntent(),true);
    }
    @Override protected void onResume(){super.onResume();foreground=true;queueSync(0);}
    @Override protected void onPause(){foreground=false;syncHandler.removeCallbacks(syncTick);super.onPause();}
    @Override protected void onDestroy(){destroyed=true;syncHandler.removeCallbacksAndMessages(null);syncWorker.shutdownNow();super.onDestroy();}
    @Override public void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("filter",filter);out.putString("folder",folder);out.putString("search",search.getText().toString());}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);handle(i,false);}
    private void colors(){
        boolean dark=(getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        bg=Color.parseColor(dark?"#111714":"#F4F7F4");surface=Color.parseColor(dark?"#202923":"#FFFFFF");
        text=Color.parseColor(dark?"#F0F6F1":"#17261D");muted=Color.parseColor(dark?"#B0C0B4":"#53695B");
        accent=Color.parseColor(dark?"#A9E8C3":"#BCE9CA");line=Color.parseColor(dark?"#37483D":"#D7E3D9");ink=Color.parseColor("#16382A");
        setTheme(dark?R.style.AppTheme:android.R.style.Theme_Material_Light_NoActionBar);
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius,boolean border){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(border)d.setStroke(dp(1),line);return d;}
    private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView label(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(null,Typeface.BOLD);return t;}
    private TextView action(String s,boolean primary,Runnable run){TextView t=label(s,14,primary?ink:text,true);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(48));t.setPadding(dp(13),dp(8),dp(13),dp(8));t.setBackground(shape(primary?accent:surface,14,!primary));t.setFocusable(true);t.setOnClickListener(v->run.run());return t;}
    private void add(LinearLayout parent,View v,int width,int height,int bottom){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(width,height);p.bottomMargin=dp(bottom);parent.addView(v,p);}
    private void weight(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.rightMargin=dp(8);l.addView(v,p);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void build(){
        root=col();root.setBackgroundColor(bg);root.setPadding(dp(18),dp(12),dp(18),dp(10));
        if(android.os.Build.VERSION.SDK_INT>=35) root.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets b=i.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout()|android.view.WindowInsets.Type.ime());v.setPadding(dp(18)+b.left,dp(12)+b.top,dp(18)+b.right,dp(10)+b.bottom);return i;});
        setContentView(root);
        LinearLayout head=row();LinearLayout titles=col();titles.addView(label("KİŞİSEL ÇALIŞMA ALANI",11,muted,true));titles.addView(label("GPT Kısayol",30,text,true));weight(head,titles);head.addView(action("+ Ekle",true,()->edit(null,null,null)));add(root,head,-1,-2,14);
        LinearLayout top=row();weight(top,action("ChatGPT ↗",false,()->launch("https://chatgpt.com/")));top.addView(action("Yedek / Ayarlar",false,this::menu));add(root,top,-1,-2,8);
        syncLabel=label(syncStatus,12,muted,true);syncLabel.setPadding(dp(4),dp(8),dp(4),dp(8));syncLabel.setOnClickListener(v->syncMenu());add(root,syncLabel,-1,-2,8);
        search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setTextColor(text);search.setHintTextColor(muted);search.setHint("Ara: sohbet, proje, klasör…");search.setPadding(dp(15),0,dp(15),0);search.setBackground(shape(surface,14,true));add(root,search,-1,dp(52),10);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){} public void onTextChanged(CharSequence s,int a,int b,int c){render();} public void afterTextChanged(Editable e){}});
        HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);filters=row();hs.addView(filters);add(root,hs,-1,-2,10);
        folderBar=label("",14,muted,true);add(root,folderBar,-1,-2,8);folderBar.setOnClickListener(v->{if(!folder.isEmpty()){int p=folder.lastIndexOf('/');folder=p<0?"":folder.substring(0,p);render();}});
        summary=label("",13,muted,false);add(root,summary,-1,-2,10);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);rows=col();scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));root.setFocusableInTouchMode(true);root.requestFocus();render();
    }
    private void filterButton(String key,String title){TextView b=action(title,key.equals(filter),()->{filter=key;folder="";render();});LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.rightMargin=dp(6);filters.addView(b,p);}
    private void render(){
        if(rows==null)return;filters.removeAllViews();filterButton("all","Tümü");filterButton("fav","★ Favoriler");filterButton("recent","Son açılan");filterButton("project","Projeler");filterButton("chat","Sohbetler");filterButton("folders","Klasörler");
        rows.removeAllViews();String q=search.getText().toString().trim().toLowerCase(TR);
        folderBar.setVisibility(filter.equals("folders")?View.VISIBLE:View.GONE);folderBar.setText(folder.isEmpty()?"Klasörler /":"‹  "+folder.replace("/"," / "));
        if(filter.equals("folders") && q.isEmpty()){
            if(!folder.isEmpty())add(rows,action("Bu klasörü ana ekrana sabitle",false,()->pinFolder(folder)),-1,-2,8);
            TreeSet<String> sub=new TreeSet<>(java.text.Collator.getInstance(TR));String prefix=folder.isEmpty()?"":folder+"/";
            for(Entry e:entries){if(e.folder.startsWith(prefix)&&!e.folder.equals(folder)){String tail=e.folder.substring(prefix.length());if(!tail.isEmpty())sub.add(tail.split("/",2)[0]);}}
            for(String n:sub){String next=prefix+n;LinearLayout f=row();weight(f,action("▰  "+n+"  ›",false,()->{folder=next;render();}));f.addView(action("Sabitle",false,()->pinFolder(next)));add(rows,f,-1,-2,8);}
        }
        ArrayList<Entry> list=new ArrayList<>();for(Entry e:entries){boolean match=filter.equals("all")||(filter.equals("fav")&&e.fav)||(filter.equals("recent")&&e.last>0)||filter.equals(e.kind)||(filter.equals("folders")&&(q.isEmpty()?e.folder.equals(folder):(folder.isEmpty()||e.folder.equals(folder)||e.folder.startsWith(folder+"/"))));if(match&&(q.isEmpty()||(e.name+" "+e.folder+" "+(e.kind.equals("chat")?"sohbet":"proje")).toLowerCase(TR).contains(q)))list.add(e);}
        Comparator<Entry> alpha=(a,b)->java.text.Collator.getInstance(TR).compare(a.name,b.name);
        if(filter.equals("recent"))list.sort(Comparator.comparingLong((Entry e)->e.last).reversed().thenComparing(alpha));else list.sort(Comparator.comparing((Entry e)->!e.fav).thenComparing(alpha));
        summary.setText(list.size()+" kısayol  ·  Toplam "+entries.size());
        if(list.isEmpty()) {TextView empty=label(entries.isEmpty()?"İlk proje veya sohbet bağlantını ekle. Android paylaş menüsünden de gönderebilirsin.":"Bu görünümde kısayol yok.",16,muted,false);empty.setPadding(dp(12),dp(20),dp(12),dp(20));add(rows,empty,-1,-2,8);}
        for(Entry e:list) card(e);
    }
    private void card(Entry e){
        LinearLayout c=col();c.setPadding(dp(14),dp(12),dp(14),dp(12));c.setBackground(shape(surface,18,true));LinearLayout h=row();TextView icon=label(e.symbol.isEmpty()?(e.kind.equals("project")?"▰":"◉"):e.symbol,24,ink,true);icon.setGravity(Gravity.CENTER);icon.setBackground(shape(accent,13,false));h.addView(icon,new LinearLayout.LayoutParams(dp(48),dp(48)));LinearLayout detail=col();detail.setPadding(dp(11),0,0,0);detail.addView(label(e.name,18,text,true));detail.addView(label((e.kind.equals("project")?"Proje":"Sohbet")+(e.folder.isEmpty()?"":" · "+e.folder.replace("/"," / ")),12,muted,false));weight(h,detail);h.addView(action(e.fav?"★":"☆",false,()->{e.fav=!e.fav;persist();render();}));add(c,h,-1,-2,12);LinearLayout buttons=row();weight(buttons,action("Aç ↗",true,()->open(e)));weight(buttons,action("Sabitle",false,()->pin(e)));buttons.addView(action("⋯",false,()->entryMenu(e)));c.addView(buttons);add(rows,c,-1,-2,10);
    }
    private void entryMenu(Entry e){new AlertDialog.Builder(this).setTitle(e.name).setItems(new String[]{"Düzenle","Bağlantıyı kopyala","Kısayolu sil"},(d,n)->{if(n==0)edit(e,null,null);else if(n==1){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(e.name,e.url));toast("Bağlantı kopyalandı");}else new AlertDialog.Builder(this).setTitle("Kısayol silinsin mi?").setMessage("ChatGPT sohbeti silinmez. Ana ekrandaki kısayol devre dışı kalır.").setNegativeButton("Vazgeç",null).setPositiveButton("Sil",(x,y)->{entries.remove(e);persist();try{getSystemService(ShortcutManager.class).disableShortcuts(Collections.singletonList(e.id),"Kısayol silindi");}catch(Exception ignored){}render();}).show();}).show();}
    private EditText field(LinearLayout l,String title,String value,String hint,int max){l.addView(label(title,13,muted,true));EditText f=new EditText(this);f.setSingleLine(true);f.setText(value);f.setHint(hint);f.setTextColor(text);f.setHintTextColor(muted);f.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)});add(l,f,-1,-2,9);return f;}
    private void edit(Entry old,String incoming,String subject){
        if(!storageReadable){toast("Önce yedekten geri yükle");return;}
        LinearLayout l=col();l.setPadding(dp(20),dp(10),dp(20),dp(5));ScrollView s=new ScrollView(this);s.addView(l);
        EditText name=field(l,"Başlık",old!=null?old.name:(subject==null?"":subject),"Örn. EKG yorumlama",150);
        EditText url=field(l,"ChatGPT bağlantısı",old!=null?old.url:(incoming==null?"":incoming),"https://chatgpt.com/…",4000);url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        l.addView(label("Tür",13,muted,true));Spinner kind=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Sohbet","Proje"});kind.setAdapter(adapter);kind.setSelection((old!=null?old.kind:incoming!=null?LinkPolicy.kind(incoming):"chat").equals("project")?1:0);add(l,kind,-1,dp(48),8);
        EditText path=field(l,"Klasör / alt klasör",old!=null?old.folder:filter.equals("folders")?folder:"","Tıp/Dahiliye/Kardiyoloji",100);
        EditText symbol=field(l,"İkon (isteğe bağlı)",old!=null?old.symbol:"","Örn. 🫀",12);
        l.addView(label("Özel sohbet için normal adresi kullan. Paylaşım bağlantısı oluşturmak gerekmez.",12,muted,false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(old==null?"Yeni kısayol":"Kısayolu düzenle").setView(s).setNegativeButton("Vazgeç",null).setPositiveButton("Kaydet",null).create();dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String n=name.getText().toString().trim(), u=LinkPolicy.validate(url.getText().toString());if(n.isEmpty()){name.setError("Başlık gir");return;}if(u==null){url.setError("Yalnızca geçerli HTTPS ChatGPT adresi");return;}
            Entry e=old==null?new Entry():old;e.name=n;e.url=u;e.kind=kind.getSelectedItemPosition()==1?"project":"chat";e.folder=LinkPolicy.normalizeFolder(path.getText().toString());e.symbol=symbol.getText().toString().trim();if(!entries.contains(e)){entries.add(e);filter="all";folder="";search.setText("");}persist();if(old!=null)refreshPin(e);dialog.dismiss();render();});
    }
    private boolean open(Entry e){if(launch(e.url)){e.last=System.currentTimeMillis();persist();render();return true;}return false;}
    private boolean launch(String raw){String u=LinkPolicy.validate(raw);if(u==null){toast("Geçersiz bağlantı");return false;}Intent web=new Intent(Intent.ACTION_VIEW,Uri.parse(u));web.addCategory(Intent.CATEGORY_BROWSABLE);try{if(prefs.getBoolean("preferApp",true)){try{startActivity(new Intent(web).setPackage("com.openai.chatgpt"));return true;}catch(ActivityNotFoundException|SecurityException ignored){}}startActivity(web);return true;}catch(ActivityNotFoundException|SecurityException ex){toast("Bağlantıyı açacak uygulama bulunamadı");return false;}}
    private ShortcutInfo info(Entry e){return new ShortcutInfo.Builder(this,e.id).setShortLabel(e.name).setLongLabel(e.name).setIcon(shortcutIcon(e.symbol)).setIntent(new Intent(this,MainActivity.class).setAction(OPEN).putExtra("id",e.id)).build();}
    private Icon shortcutIcon(String symbol){
        if(symbol.isEmpty())return Icon.createWithResource(this,R.drawable.ic_launcher);
        android.graphics.Bitmap bmp=android.graphics.Bitmap.createBitmap(192,192,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas=new android.graphics.Canvas(bmp);android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.parseColor("#BCE9CA"));canvas.drawRoundRect(4,4,188,188,44,44,paint);
        paint.setColor(ink);paint.setTextAlign(android.graphics.Paint.Align.CENTER);paint.setTextSize(88);
        float w=paint.measureText(symbol);if(w>144)paint.setTextSize(88*144/w);
        android.graphics.Paint.FontMetrics fm=paint.getFontMetrics();canvas.drawText(symbol,96,96-(fm.ascent+fm.descent)/2,paint);return Icon.createWithBitmap(bmp);
    }
    private void pin(Entry e){try{requestPin(info(e));}catch(Exception ex){toast("Kısayol oluşturulamadı");}}
    private void refreshPin(Entry e){try{ShortcutManager m=getSystemService(ShortcutManager.class);if(m.getPinnedShortcuts().stream().anyMatch(x->x.getId().equals(e.id)))m.updateShortcuts(Collections.singletonList(info(e)));}catch(Exception ignored){}}
    private void pinFolder(String p){String id="folder-"+UUID.nameUUIDFromBytes(p.getBytes(StandardCharsets.UTF_8));String shortName=p.substring(p.lastIndexOf('/')+1);ShortcutInfo i=new ShortcutInfo.Builder(this,id).setShortLabel(shortName).setLongLabel(p).setIcon(Icon.createWithResource(this,R.drawable.ic_launcher)).setIntent(new Intent(this,MainActivity.class).setAction(FOLDER).putExtra("folder",p)).build();requestPin(i);}
    private void requestPin(ShortcutInfo i){try{ShortcutManager m=getSystemService(ShortcutManager.class);if(m!=null&&m.isRequestPinShortcutSupported()){if(m.requestPinShortcut(i,null))toast("Ana ekran onayını ver");else toast("Sabitleme isteği kabul edilmedi");}else toast("Ana ekran uygulaman sabitlemeyi desteklemiyor");}catch(Exception e){toast("Sabitleme başlatılamadı");}}
    private void handle(Intent i,boolean fresh){if(i==null)return;String a=i.getAction();if(OPEN.equals(a)){String id=i.getStringExtra("id");for(Entry e:entries)if(e.id.equals(id)){if(open(e)&&fresh)finish();return;}toast("Kısayol bulunamadı");}else if(FOLDER.equals(a)){folder=LinkPolicy.normalizeFolder(Optional.ofNullable(i.getStringExtra("folder")).orElse(""));filter="folders";search.setText("");render();}else if("com.gptkisayol.launcher.WIDGET_LIST".equals(a)){String f=i.getStringExtra("filter");filter=("fav".equals(f)||"recent".equals(f))?f:"all";folder="";search.setText("");render();}else if(Intent.ACTION_SEND.equals(a)){String url=LinkPolicy.extract(i.getStringExtra(Intent.EXTRA_TEXT));if(url==null)toast("Paylaşılan metinde ChatGPT bağlantısı yok");else edit(null,url,i.getStringExtra(Intent.EXTRA_SUBJECT));}}
    private void load(){try{JSONArray a=new JSONArray(prefs.getString("entries","[]"));HashSet<String> ids=new HashSet<>();for(int i=0;i<a.length();i++){Entry e=Entry.read(a.getJSONObject(i),true);if(!ids.add(e.id))throw new JSONException("Tekrarlı kimlik");entries.add(e);}}catch(Exception ex){entries.clear();storageReadable=false;}}
    private JSONArray array()throws JSONException{JSONArray a=new JSONArray();for(Entry e:entries)a.put(e.json());return a;}
    private void persist(){
        if(!storageReadable){toast("Yerel kayıt korunuyor");return;}
        try{
            JSONArray data=array();
            JSONObject next=CloudSync.capture(syncState,data,syncDevice);
            if(!prefs.edit().putString("entries",data.toString()).putString("syncRecords",next.toString()).commit())throw new IOException("Kayıt yazılamadı");
            syncState=next;syncPending=true;ShortcutWidget.refresh(this);queueSync(1000);
        }catch(Exception ex){toast("Kayıt yazılamadı; yedek al");}
    }
    private void initSync(){
        syncDevice=CloudSync.device(prefs);
        try{syncState=CloudSync.load(prefs);if(storageReadable)syncState=CloudSync.capture(syncState,array(),syncDevice);}
        catch(Exception ex){storageReadable=false;syncStatus="Yerel senkronizasyon kaydı okunamadı";return;}
        try{syncConfig=SyncSecrets.read(prefs);if(syncConfig!=null)syncStatus="Senkronizasyon etkin · bağlanıyor";}
        catch(Exception ex){syncStatus="Senkronizasyon ayarları okunamadı · yeniden kur";}
    }
    private void status(String s){syncStatus=s;if(syncLabel!=null)syncLabel.setText(s);}
    private void queueSync(long delay){syncHandler.removeCallbacks(syncTick);if(foreground&&syncConfig!=null&&!destroyed)syncHandler.postDelayed(syncTick,delay);}
    private void startSync(boolean manual){
        if(syncConfig==null||!storageReadable){if(manual)toast("Önce senkronizasyonu ayarla");return;}
        if(syncBusy){syncPending=true;return;}
        try{
            final CloudSync.Config cfg=syncConfig;final JSONObject snapshot=CloudSync.copy(syncState);final int epoch=syncEpoch;
            syncBusy=true;syncPending=false;status("Senkronize ediliyor…");
            syncWorker.execute(()->{
                JSONObject result=null;String error=null;
                try{result=CloudSync.sync(cfg,snapshot);}catch(Exception ex){error=ex.getMessage();if(error==null)error="Bağlantı kurulamadı";}
                final JSONObject remote=result;final String failure=error;
                syncHandler.post(()->{
                    syncBusy=false;if(destroyed)return;if(epoch!=syncEpoch){queueSync(0);return;}
                    if(failure!=null){status("Senkronizasyon hatası · "+failure);if(manual)toast(failure);queueSync(30000);return;}
                    try{
                        JSONObject combined=CloudSync.merge(syncState,remote);boolean pending=!CloudSync.equal(combined,remote);
                        applySynced(combined);
                        status("Senkronize · "+new java.text.SimpleDateFormat("HH:mm:ss",TR).format(new Date()));
                        if(manual)toast("Senkronizasyon tamamlandı");
                        queueSync(pending||syncPending?1000:30000);
                    }catch(Exception ex){status("Senkronizasyon verisi kaydedilemedi");queueSync(30000);}
                });
            });
        }catch(Exception ex){syncBusy=false;status("Senkronizasyon başlatılamadı");queueSync(30000);}
    }
    private void applySynced(JSONObject state)throws Exception{
        JSONArray a=CloudSync.live(state);ArrayList<Entry> parsed=new ArrayList<>();HashSet<String> ids=new HashSet<>();
        for(int i=0;i<a.length();i++){Entry e=Entry.read(a.getJSONObject(i),true);if(!ids.add(e.id))throw new JSONException("Tekrarlı kayıt");parsed.add(e);}
        if(!prefs.edit().putString("entries",a.toString()).putString("syncRecords",state.toString()).commit())throw new IOException("Kayıt yazılamadı");
        HashMap<String,Entry> existing=new HashMap<>();for(Entry e:entries)existing.put(e.id,e);
        entries.clear();
        for(Entry n:parsed){Entry e=existing.remove(n.id);if(e==null)e=n;else{e.name=n.name;e.url=n.url;e.kind=n.kind;e.folder=n.folder;e.symbol=n.symbol;e.fav=n.fav;e.last=n.last;}entries.add(e);}
        syncState=state;
        try{ShortcutManager sm=getSystemService(ShortcutManager.class);if(!existing.isEmpty())sm.disableShortcuts(new ArrayList<>(existing.keySet()),"Kısayol silindi");}catch(Exception ignored){}
        for(Entry e:entries)refreshPin(e);ShortcutWidget.refresh(this);render();
    }
    private void syncMenu(){
        if(syncConfig==null){setupSync();return;}
        new AlertDialog.Builder(this).setTitle("Cihazlar arası senkronizasyon").setItems(new String[]{"Şimdi senkronize et","Bağlantıyı düzenle","Senkronizasyonu kapat"},(d,n)->{
            if(n==0)startSync(true);else if(n==1)setupSync();else new AlertDialog.Builder(this).setTitle("Senkronizasyon kapatılsın mı?").setMessage("Yerel kayıtlar ve uzak şifreli kasa korunur.").setNegativeButton("Vazgeç",null).setPositiveButton("Kapat",(x,y)->{prefs.edit().remove("syncConfig").commit();syncConfig=null;syncEpoch++;syncHandler.removeCallbacks(syncTick);status("Senkronizasyon kapalı");}).show();
        }).show();
    }
    private void setupSync(){
        LinearLayout l=col();l.setPadding(dp(20),dp(10),dp(20),dp(5));ScrollView scroll=new ScrollView(this);scroll.addView(l);
        l.addView(label("Ayrı ve gizli bir GitHub deposu oluştur (README ile başlat). Yalnız bu depoya Contents: Read and write izni olan fine-grained token kullan. Aynı depo ve kasa parolasını her cihazda gir. Mevcut kayıtlar birleşir.",13,muted,false));
        EditText r=field(l,"Gizli depo (kullanıcı/depo)",syncConfig==null?"":syncConfig.repo,"kullanici/gpt-kisayol-sync",200);
        EditText t=field(l,"GitHub erişim anahtarı",syncConfig==null?"":syncConfig.token,"Fine-grained PAT",512);
        EditText p=field(l,"Kasa parolası (en az 12 karakter)",syncConfig==null?"":syncConfig.password,"Her cihazda aynı güçlü parola",256);
        t.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);p.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        l.addView(label("Bağlantılar gönderilmeden önce AES-GCM ile şifrelenir. Anahtar ve parola Android Keystore ile korunur. Uzak depoyu herkese açık yapma.",12,muted,false));
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Senkronizasyon kurulumu").setView(scroll).setNegativeButton("Vazgeç",null).setPositiveButton("Bağlan",null).create();d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            CloudSync.Config c=new CloudSync.Config(r.getText().toString(),t.getText().toString(),p.getText().toString());
            if(!c.valid()){toast("Depo, erişim anahtarı ve en az 12 karakterlik parola gerekli");return;}
            try{SyncSecrets.save(prefs,c);syncConfig=c;syncEpoch++;status("Senkronizasyon etkin · bağlanıyor");d.dismiss();queueSync(0);}catch(Exception ex){toast("Güvenli ayar kaydedilemedi");}
        });
    }
    private void menu(){String pref=prefs.getBoolean("preferApp",true)?"Açma tercihi: ChatGPT öncelikli":"Açma tercihi: Android varsayılanı";new AlertDialog.Builder(this).setTitle("Yedek ve ayarlar").setItems(new String[]{"JSON yedek al","JSON yedekten yükle (birleştir)",pref,"Gizlilik ve bağlantılar","Cihazlar arası senkronizasyon"},(d,n)->{if(n==0){Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"gpt-kisayol-yedek.json");startActivityForResult(i,EXPORT);}else if(n==1){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");startActivityForResult(i,IMPORT);}else if(n==2){prefs.edit().putBoolean("preferApp",!prefs.getBoolean("preferApp",true)).apply();toast("Açma tercihi değişti");}else if(n==4)syncMenu();else new AlertDialog.Builder(this).setTitle("Gizlilik").setMessage("Bağlantılar cihazda tutulur; isteğe bağlı senkronizasyonda yalnızca seçtiğin gizli GitHub deposuna şifreli kasa gönderilir. ChatGPT hesabı şifresi veya API anahtarı istenmez. JSON yedeğini yalnız güvendiğin yerde sakla.").setPositiveButton("Tamam",null).show();}).show();}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();try{if(req==EXPORT){if(!storageReadable)throw new IOException("Yerel kayıt okunamadı");try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Dosya açılamadı");out.write(new JSONObject().put("version",1).put("shortcuts",array()).toString(2).getBytes(StandardCharsets.UTF_8));}toast("Yedek kaydedildi");}else if(req==IMPORT){byte[] bytes;try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in==null)throw new IOException("Dosya açılamadı");byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>5_000_000)throw new IOException("Yedek çok büyük");}bytes=out.toByteArray();}JSONObject obj=new JSONObject(new String(bytes,StandardCharsets.UTF_8));if(obj.getInt("version")!=1)throw new JSONException("Desteklenmeyen yedek");JSONArray a=obj.getJSONArray("shortcuts");ArrayList<Entry> imported=new ArrayList<>();for(int j=0;j<a.length();j++)imported.add(Entry.read(a.getJSONObject(j),false));if(!storageReadable){new AlertDialog.Builder(this).setTitle("Bozuk kaydın üzerine yazılsın mı?").setMessage("Yedekteki kayıtlar geri yüklenir.").setNegativeButton("Vazgeç",null).setPositiveButton("Geri yükle",(d,n)->{storageReadable=true;merge(imported);}).show();}else merge(imported);}}catch(Exception ex){toast("Dosya işlemi başarısız: "+ex.getMessage());}}
    private void merge(List<Entry> imported){int n=0;for(Entry e:imported){boolean duplicate=false;for(Entry old:entries)if(old.name.equals(e.name)&&old.url.equals(e.url)&&old.folder.equals(e.folder)){duplicate=true;break;}if(!duplicate){entries.add(e);n++;}}persist();filter="all";folder="";search.setText("");render();toast(n+" yeni kısayol eklendi");}
}
