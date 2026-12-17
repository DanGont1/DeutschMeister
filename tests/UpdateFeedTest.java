import com.deutschmeister.core.UpdateFeed;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HexFormat;
public class UpdateFeedTest {
    static int checks;
    static void ok(boolean b){if(!b)throw new AssertionError("check "+(checks+1));checks++;}
    static ByteArrayInputStream in(String s){return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));}
    static void rejects(String s)throws Exception{try{UpdateFeed.parse(in(s));throw new AssertionError("accepted invalid manifest");}catch(IOException expected){checks++;}}
    public static void main(String[] args)throws Exception{
        String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest("sample".getBytes(StandardCharsets.UTF_8)));
        String good="format=1\nversionCode=1014\nversionName=2.8.1014\nandroidSha256="+hash+"\nwindowsSha256="+hash+"\n";
        UpdateFeed.Release r=UpdateFeed.parse(in(good));ok(r.code==1014);ok(r.version.equals("2.8.1014"));ok(r.androidSha256.equals(hash));ok(r.windowsSha256.equals(hash));
        ok(UpdateFeed.assetUrl("DanGont1/DeutschMeister",r,false).endsWith("/dm-1014/DeutschMeister-Android.apk"));ok(UpdateFeed.assetUrl("DanGont1/DeutschMeister",r,true).endsWith("/dm-1014/DeutschMeister-Windows.zip"));
        rejects(good.replace("format=1","format=2"));rejects(good.replace("1014\nversionName","-1\nversionName"));rejects(good.replace("versionName=2.8.1014","versionName=../bad"));rejects(good.replace(hash,"bad"));rejects(good+"x="+"a".repeat(20000));
        try{UpdateFeed.assetUrl("../evil",r,true);throw new AssertionError();}catch(IllegalArgumentException expected){checks++;}
        File dir=Files.createTempDirectory("dm-updater-test").toFile();File f=new File(dir,"app.zip");
        UpdateFeed.receive(in("sample"),f,hash,null);ok(Files.readString(f.toPath()).equals("sample"));
        try{UpdateFeed.receive(in("corrupt"),f,hash,null);throw new AssertionError();}catch(IOException expected){checks++;}
        ok(Files.readString(f.toPath()).equals("sample"));ok(dir.list().length==1);
        f.delete();dir.delete();System.out.println("UpdateFeedTest: "+checks+" checks passed");
    }
}
