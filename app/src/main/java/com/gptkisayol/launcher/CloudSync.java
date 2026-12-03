package com.gptkisayol.launcher;

import android.content.SharedPreferences;
import android.util.Base64;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.util.*;

final class CloudSync {
    private static final String FILE="gpt-kisayol.vault.json";
    private static final int MAX=700000;
    static final class Config {
        final String repo, token, password;
        Config(String r,String t,String p){repo=r.trim();token=t.trim();password=p;}
        boolean valid(){return repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")&&!repo.contains("..")&&!token.isEmpty()&&password.length()>=12;}
    }
    static JSONObject copy(JSONObject o)throws JSONException{return new JSONObject(o.toString());}
    static String device(SharedPreferences p){String d=p.getString("syncDevice","");if(d.isEmpty()){d=UUID.randomUUID().toString();p.edit().putString("syncDevice",d).commit();}return d;}
    static JSONObject load(SharedPreferences p)throws JSONException{return new JSONObject(p.getString("syncRecords","{}"));}
    static long clock(JSONObject state)throws JSONException{long v=System.currentTimeMillis();Iterator<String> it=state.keys();while(it.hasNext())v=Math.max(v,state.getJSONObject(it.next()).getLong("v"));return v;}
    // Capture local changes including deletions. IDs are stable across devices.
    static JSONObject capture(JSONObject previous,JSONArray live,String device)throws JSONException{
        JSONObject out=copy(previous);HashSet<String> seen=new HashSet<>();long v=clock(out);
        for(int i=0;i<live.length();i++){
            JSONObject e=live.getJSONObject(i);String id=e.getString("id");seen.add(id);
            JSONObject old=out.optJSONObject(id);
            if(old==null||old.optBoolean("deleted")||!same(old.optJSONObject("data"),e)){
                out.put(id,new JSONObject().put("v",++v).put("device",device).put("deleted",false).put("data",e));
            }
        }
        Iterator<String> keys=out.keys();ArrayList<String> gone=new ArrayList<>();
        while(keys.hasNext()){String id=keys.next();if(!seen.contains(id)&&!out.getJSONObject(id).optBoolean("deleted"))gone.add(id);}
        for(String id:gone)out.put(id,new JSONObject().put("v",++v).put("device",device).put("deleted",true));
        return out;
    }
    private static boolean same(JSONObject a,JSONObject b){
        if(a==null||b==null)return a==b;
        for(String k:new String[]{"id","name","url","kind","folder","symbol","fav","last"})if(!Objects.equals(String.valueOf(a.opt(k)),String.valueOf(b.opt(k))))return false;
        return true;
    }
    static JSONObject merge(JSONObject a,JSONObject b)throws JSONException{
        JSONObject out=copy(a);Iterator<String> keys=b.keys();
        while(keys.hasNext()){
            String id=keys.next();JSONObject n=b.getJSONObject(id),o=out.optJSONObject(id);
            if(o==null||n.getLong("v")>o.getLong("v")||(n.getLong("v")==o.getLong("v")&&n.getString("device").compareTo(o.getString("device"))>0))out.put(id,n);
        }return out;
    }
    static boolean equal(JSONObject a,JSONObject b)throws JSONException{
        if(a.length()!=b.length())return false;Iterator<String> keys=a.keys();
        while(keys.hasNext()){String k=keys.next();JSONObject x=a.getJSONObject(k),y=b.optJSONObject(k);if(y==null||x.getLong("v")!=y.getLong("v")||!x.getString("device").equals(y.getString("device"))||x.optBoolean("deleted")!=y.optBoolean("deleted")||!same(x.optJSONObject("data"),y.optJSONObject("data")))return false;}return true;
    }
    static JSONArray live(JSONObject s)throws JSONException{
        JSONArray a=new JSONArray();Iterator<String> keys=s.keys();while(keys.hasNext()){JSONObject r=s.getJSONObject(keys.next());if(!r.optBoolean("deleted"))a.put(r.getJSONObject("data"));}return a;
    }
    private static byte[] random(int n){byte[] b=new byte[n];new SecureRandom().nextBytes(b);return b;}
    private static String b64(byte[] b){return Base64.encodeToString(b,Base64.NO_WRAP);}
    private static byte[] un64(String s){return Base64.decode(s,Base64.DEFAULT);}
    private static SecretKeySpec key(String p,byte[] salt)throws Exception{
        PBEKeySpec spec=new PBEKeySpec(p.toCharArray(),salt,210000,256);
        try{return new SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(),"AES");}finally{spec.clearPassword();}
    }
    static String seal(JSONObject state,String pass)throws Exception{
        byte[] salt=random(16),iv=random(12);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key(pass,salt),new GCMParameterSpec(128,iv));c.updateAAD("GPT-Kisayol-v1".getBytes(StandardCharsets.UTF_8));
        byte[] bytes=c.doFinal(state.toString().getBytes(StandardCharsets.UTF_8));
        String out=new JSONObject().put("version",1).put("salt",b64(salt)).put("iv",b64(iv)).put("data",b64(bytes)).toString();
        if(out.getBytes(StandardCharsets.UTF_8).length>MAX)throw new IOException("Senkronizasyon arşivi çok büyük");return out;
    }
    static JSONObject unseal(String s,String pass)throws Exception{
        JSONObject o=new JSONObject(s);if(o.getInt("version")!=1)throw new IOException("Desteklenmeyen kasa sürümü");
        byte[] salt=un64(o.getString("salt")),iv=un64(o.getString("iv"));if(salt.length!=16||iv.length!=12)throw new IOException("Geçersiz kasa");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(pass,salt),new GCMParameterSpec(128,iv));c.updateAAD("GPT-Kisayol-v1".getBytes(StandardCharsets.UTF_8));
        try{return new JSONObject(new String(c.doFinal(un64(o.getString("data"))),StandardCharsets.UTF_8));}catch(AEADBadTagException e){throw new IOException("Senkronizasyon parolası yanlış veya kasa bozuk");}
    }
    private static final class Response{int code;JSONObject body;Response(int c,JSONObject b){code=c;body=b;}}
    private static Response request(Config c,String path,String method,JSONObject body)throws Exception{
        HttpURLConnection h=(HttpURLConnection)new URL("https://api.github.com/repos/"+c.repo+path).openConnection();
        h.setInstanceFollowRedirects(false);h.setConnectTimeout(15000);h.setReadTimeout(15000);h.setRequestMethod(method);h.setRequestProperty("Authorization","Bearer "+c.token);h.setRequestProperty("Accept","application/vnd.github+json");h.setRequestProperty("X-GitHub-Api-Version","2022-11-28");h.setRequestProperty("User-Agent","GPT-Kisayol-Android");
        try{
            if(body!=null){h.setDoOutput(true);h.setRequestProperty("Content-Type","application/json");try(OutputStream o=h.getOutputStream()){o.write(body.toString().getBytes(StandardCharsets.UTF_8));}}
            int status=h.getResponseCode();InputStream in=status<400?h.getInputStream():h.getErrorStream();
            if(in==null)return new Response(status,new JSONObject());
            try(InputStream i=in;ByteArrayOutputStream o=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=i.read(buf))!=-1){o.write(buf,0,n);if(o.size()>2000000)throw new IOException("Sunucu yanıtı çok büyük");}String raw=new String(o.toByteArray(),StandardCharsets.UTF_8);JSONObject b;try{b=new JSONObject(raw);}catch(JSONException ex){b=new JSONObject();}return new Response(status,b);}
        }finally{h.disconnect();}
    }
    static JSONObject sync(Config c,JSONObject local)throws Exception{
        if(!c.valid())throw new IOException("Depo, erişim anahtarı veya parola geçersiz");
        Response repo=request(c,"","GET",null);
        if(repo.code!=200)throw new IOException("Gizli depoya erişilemedi (HTTP "+repo.code+")");
        if(!repo.body.optBoolean("private"))throw new IOException("Güvenlik: yalnızca gizli GitHub deposu kullanılabilir");
        String branch=repo.body.getString("default_branch");
        String endpoint="/contents/"+FILE;
        String ref="?ref="+URLEncoder.encode(branch,"UTF-8");
        for(int attempt=0;attempt<4;attempt++){
            Response read=request(c,endpoint+ref,"GET",null);
            JSONObject remote;String sha=null;
            if(read.code==200){
                if(!"base64".equals(read.body.optString("encoding")))throw new IOException("Kasa boyutu desteklenmiyor");
                remote=unseal(new String(un64(read.body.getString("content")),StandardCharsets.UTF_8),c.password);sha=read.body.getString("sha");
            }else if(read.code==404){remote=new JSONObject();}
            else throw new IOException("Kasa okunamadı (HTTP "+read.code+")");
            JSONObject combined=merge(local,remote);
            if(equal(combined,remote)&&sha!=null)return combined;
            JSONObject put=new JSONObject().put("message","Encrypted shortcut sync").put("branch",branch).put("content",b64(seal(combined,c.password).getBytes(StandardCharsets.UTF_8)));
            if(sha!=null)put.put("sha",sha);
            Response write=request(c,endpoint,"PUT",put);
            if(write.code==200||write.code==201)return combined;
            if(write.code!=409&&write.code!=422)throw new IOException("Kasa yazılamadı (HTTP "+write.code+")");
            Thread.sleep(300L*(attempt+1));
        }
        throw new IOException("Eşzamanlı değişiklik veya depo henüz başlatılmamış; yeniden dene");
    }
}
