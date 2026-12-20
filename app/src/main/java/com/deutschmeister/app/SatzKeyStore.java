package com.deutschmeister.app;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** Key is encrypted at rest; ciphertext stays outside Android Auto Backup. */
final class SatzKeyStore {
    private static final Secret GROQ=new Secret("dm_groq_key_v2");
    static final Secret LIBRARY=new Secret("dm_library_admin_v1");
    static void save(Context c,String key)throws Exception{GROQ.save(c,key);}
    static String load(Context c)throws Exception{return GROQ.load(c);}
    static void clear(Context c)throws Exception{GROQ.clear(c);}
    static final class Secret {
    private final String ALIAS;
    private Secret(String alias){ALIAS=alias;}
    private AtomicFile file(Context c){return new AtomicFile(new File(c.getNoBackupFilesDir(),ALIAS+".enc"));}
    private static KeyStore store() throws Exception {KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);return ks;}
    synchronized void save(Context c,String key)throws Exception{
        if(key.isEmpty()){clear(c);return;}
        KeyStore ks=store();if(!ks.containsAlias(ALIAS)){KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");kg.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());kg.generateKey();}
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,ks.getKey(ALIAS,null));byte[] iv=cipher.getIV(), encrypted=cipher.doFinal(key.getBytes(StandardCharsets.UTF_8));AtomicFile f=file(c);FileOutputStream stream=f.startWrite();try{DataOutputStream out=new DataOutputStream(stream);out.writeInt(iv.length);out.write(iv);out.write(encrypted);out.flush();f.finishWrite(stream);}catch(Exception e){f.failWrite(stream);throw e;}
    }
    synchronized String load(Context c)throws Exception{
        AtomicFile f=file(c);byte[] data;try{data=f.readFully();}catch(FileNotFoundException e){return "";}if(data.length>8192)throw new IOException("Invalid key file");DataInputStream in=new DataInputStream(new ByteArrayInputStream(data));int n=in.readInt();if(n!=12)throw new IOException("Invalid IV");byte[] iv=new byte[n];in.readFully(iv);byte[] encrypted=new byte[in.available()];in.readFully(encrypted);Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,store().getKey(ALIAS,null),new GCMParameterSpec(128,iv));return new String(cipher.doFinal(encrypted),StandardCharsets.UTF_8);
    }
    synchronized void clear(Context c)throws Exception{file(c).delete();KeyStore ks=store();if(ks.containsAlias(ALIAS))ks.deleteEntry(ALIAS);}
}
}
