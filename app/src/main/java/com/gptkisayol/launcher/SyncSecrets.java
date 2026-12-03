package com.gptkisayol.launcher;
import android.content.SharedPreferences;
import android.security.keystore.*;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

final class SyncSecrets {
    private static final String ALIAS="gpt-kisayol-sync-config";
    private static javax.crypto.SecretKey key()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(ALIAS)){
            KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());g.generateKey();
        }return (javax.crypto.SecretKey)ks.getKey(ALIAS,null);
    }
    static void save(SharedPreferences p,CloudSync.Config cfg)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());
        byte[] data=c.doFinal(new JSONObject().put("repo",cfg.repo).put("token",cfg.token).put("password",cfg.password).toString().getBytes(StandardCharsets.UTF_8));
        if(!p.edit().putString("syncConfig",new JSONObject().put("iv",Base64.encodeToString(c.getIV(),Base64.NO_WRAP)).put("data",Base64.encodeToString(data,Base64.NO_WRAP)).toString()).commit())throw new Exception("Ayar kaydedilemedi");
    }
    static CloudSync.Config read(SharedPreferences p)throws Exception{
        String s=p.getString("syncConfig",null);if(s==null)return null;
        JSONObject j=new JSONObject(s);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(j.getString("iv"),Base64.DEFAULT)));
        JSONObject o=new JSONObject(new String(c.doFinal(Base64.decode(j.getString("data"),Base64.DEFAULT)),StandardCharsets.UTF_8));return new CloudSync.Config(o.getString("repo"),o.getString("token"),o.getString("password"));
    }
}
