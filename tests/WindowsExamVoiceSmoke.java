import com.deutschmeister.app.ExamAudioBank;
import com.deutschmeister.desktop.ExamVoicePack;
import com.deutschmeister.desktop.VoiceRotation;
import kotlin.Unit;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.sound.sampled.*;

/** Synthetic fixture only: tests archive coverage, PCM joining and scope, not voice quality. */
public class WindowsExamVoiceSmoke {
    static byte[] clip()throws Exception{
        int rate=22050,n=rate/4;byte[] pcm=new byte[n*2];
        for(int i=rate/25;i<n-rate/25;i++){int v=(int)(4000*Math.sin(2*Math.PI*440*i/rate));pcm[i*2]=(byte)v;pcm[i*2+1]=(byte)(v>>8);}
        ByteArrayOutputStream o=new ByteArrayOutputStream();try(AudioInputStream in=new AudioInputStream(new ByteArrayInputStream(pcm),new AudioFormat(rate,16,1,true,false),n)){AudioSystem.write(in,AudioFileFormat.Type.WAVE,o);}return o.toByteArray();
    }
    static Path fixture(Path dir,boolean full,boolean bad)throws Exception{
        Path p=Files.createTempFile(dir,"exam-voice-",".zip");String[][] catalog=ExamAudioBank.catalog(full);byte[] wave=clip();
        try(ZipOutputStream z=new ZipOutputStream(Files.newOutputStream(p))){Properties m=new Properties();m.setProperty("format",ExamAudioBank.FORMAT);m.setProperty("id",UUID.randomUUID().toString());m.setProperty("voice","Fixture");m.setProperty("complete",Boolean.toString(full));m.setProperty("count",Integer.toString(catalog.length));z.putNextEntry(new ZipEntry("manifest.properties"));m.store(z,"test only");z.closeEntry();for(String[] c:catalog){if(bad&&c[0].equals("letter-Z"))continue;z.putNextEntry(new ZipEntry("clips/"+c[0]+".wav"));z.write(wave);z.closeEntry();}}
        return p;
    }
    public static void main(String[] args)throws Exception{
        Path dir=Path.of(args[0]);Files.createDirectories(dir);ExamVoicePack b=ExamVoicePack.INSTANCE;
        for(boolean full:new boolean[]{false,true}){
            ExamVoicePack.Pack p=b.importFile(fixture(dir,full,false));if(p.getComplete()!=full||!b.list().contains(p))throw new AssertionError("Pack not available after import");
            for(boolean spelling:new boolean[]{false,true}){
                Path wav=Files.createTempFile(dir,"result-",".wav");b.render(p,"Schneider","0176 24 315 0 87",spelling,wav,(x,y)->Unit.INSTANCE);
                try(AudioInputStream in=AudioSystem.getAudioInputStream(wav.toFile())){if(in.getFormat().getSampleRate()!=24000||in.getFrameLength()<24000||in.getFrameLength()>24000*10)throw new AssertionError("Bad joined WAV");}
            }
        }
        try{b.importFile(fixture(dir,false,true));throw new AssertionError("Incomplete pack accepted");}catch(IllegalArgumentException expected){}
        List<String> old=VoiceRotation.INSTANCE.options(Arrays.asList("Pocket DE \u00b7 anna","Piper \u00b7 de_DE-thorsten-high","Piper \u00b7 de_DE-mls-medium \u00b7 Sprecher 0","Microsoft Hedda"));
        if(old.stream().anyMatch(v->v.startsWith("Pocket")||v.contains("mls"))||!old.contains("Piper \u00b7 de_DE-thorsten-high"))throw new AssertionError("Legacy modules receive new voices");
        System.out.println("PASS compact/full private ZIP import, incomplete pack rejection, PCM assembly, legacy voice isolation (synthetic test)");
    }
}
