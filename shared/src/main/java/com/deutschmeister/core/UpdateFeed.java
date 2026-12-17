package com.deutschmeister.core;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Properties;
import java.util.Locale;
import java.util.function.LongConsumer;

/** A public HTTPS release feed. No credentials are embedded in either application. */
public final class UpdateFeed {
    public static final String MANIFEST = "update.properties";
    public static final String APK = "DeutschMeister-Android.apk";
    public static final String WINDOWS = "DeutschMeister-Windows.zip";
    private static final long MAX_MANIFEST = 16_384L, MAX_ASSET = 1_500_000_000L;
    private UpdateFeed() {}
    public static final class Release {
        public final long code;
        public final String version, androidSha256, windowsSha256;
        Release(long code,String version,String a,String w) { this.code=code;this.version=version;androidSha256=a;windowsSha256=w; }
    }
    private static String base(String repo) {
        if(repo==null || !repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) throw new IllegalArgumentException("Update-Repository ungültig.");
        for(String part:repo.split("/")) if(part.equals(".")||part.equals("..")) throw new IllegalArgumentException("Update-Repository ungültig.");
        return "https://github.com/"+repo+"/releases/";
    }
    public static Release parse(InputStream input) throws IOException {
        ByteArrayOutputStream data=new ByteArrayOutputStream();copy(input,data,MAX_MANIFEST,null,null);
        Properties p=new Properties();p.load(new StringReader(new String(data.toByteArray(),StandardCharsets.UTF_8)));
        try {
            if(!"1".equals(p.getProperty("format"))) throw new IllegalArgumentException();
            long code=Long.parseLong(p.getProperty("versionCode",""));
            String version=p.getProperty("versionName", ""), a=p.getProperty("androidSha256",""), w=p.getProperty("windowsSha256","");
            if(code<=0 || code>2_100_000_000L || !version.matches("[0-9]+\\.[0-9]+\\.[0-9]+") || !a.matches("[0-9a-f]{64}") || !w.matches("[0-9a-f]{64}")) throw new IllegalArgumentException();
            return new Release(code,version,a,w);
        } catch(RuntimeException e) {throw new IOException("Ungültige Update-Informationen.",e);}
    }
    private static HttpURLConnection connect(String address) throws IOException {
        URL url=new URL(address);
        for(int i=0;i<8;i++) {
            String host=url.getHost().toLowerCase(Locale.ROOT);
            if(!"https".equals(url.getProtocol()) || !(host.equals("github.com")||host.endsWith(".githubusercontent.com"))) throw new IOException("Nicht vertrauenswürdige Update-Adresse.");
            HttpURLConnection c=(HttpURLConnection)url.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);
            c.setUseCaches(false);c.setRequestProperty("Cache-Control","no-cache, no-store, max-age=0");c.setRequestProperty("Pragma","no-cache");c.setRequestProperty("User-Agent","DeutschMeister-Updater/2");c.setRequestProperty("Accept","application/octet-stream");
            int status=c.getResponseCode();
            if(status>=300&&status<400){String location=c.getHeaderField("Location");c.disconnect();if(location==null)throw new IOException("Update-Weiterleitung fehlt.");url=new URL(url,location);continue;}
            if(status!=200){c.disconnect();throw new IOException(status==404?"Keine öffentliche Update-Freigabe gefunden (GitHub).":"Update-Server: HTTP "+status);}
            return c;
        }
        throw new IOException("Zu viele Update-Weiterleitungen.");
    }
    public static Release latest(String repo) throws IOException {
        HttpURLConnection c=connect(base(repo)+"latest/download/"+MANIFEST+"?dm_check="+System.currentTimeMillis());
        try(InputStream in=c.getInputStream()){return parse(in);}finally{c.disconnect();}
    }
    public static String assetUrl(String repo, Release release, boolean windows) {
        return base(repo)+"download/dm-"+release.code+"/"+(windows?WINDOWS:APK);
    }
    public static void download(String repo,Release release,boolean windows,File target,LongConsumer progress) throws IOException {
        HttpURLConnection c=connect(assetUrl(repo,release,windows));
        try(InputStream in=c.getInputStream()) { receive(in,target,windows?release.windowsSha256:release.androidSha256,progress); }
        finally {c.disconnect();}
    }
    /** Write only a hash-verified completed file; interrupted or corrupted data is removed. */
    public static void receive(InputStream in,File target,String expected,LongConsumer progress) throws IOException {
        File dir=target.getAbsoluteFile().getParentFile();if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Update-Ordner konnte nicht erstellt werden.");
        File part=File.createTempFile("dm-update-",".part",dir);
        try {
            MessageDigest hash=MessageDigest.getInstance("SHA-256");
            try(OutputStream out=new BufferedOutputStream(new FileOutputStream(part))){copy(in,out,MAX_ASSET,hash,progress);}
            if(!hex(hash.digest()).equals(expected))throw new IOException("SHA-256 stimmt nicht. Update wurde verworfen.");
            java.nio.file.Files.move(part.toPath(),target.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch(java.security.NoSuchAlgorithmException e){throw new IOException(e);} finally {if(part.exists())part.delete();}
    }
    private static void copy(InputStream in,OutputStream out,long max,MessageDigest hash,LongConsumer progress) throws IOException {
        byte[] buffer=new byte[65536];long n=0;int len;
        while((len=in.read(buffer))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Update abgebrochen.");n+=len;if(n>max)throw new IOException("Update-Datei ist zu groß.");out.write(buffer,0,len);if(hash!=null)hash.update(buffer,0,len);if(progress!=null)progress.accept(n);}
    }
    private static String hex(byte[] data){StringBuilder s=new StringBuilder();for(byte b:data)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
}
