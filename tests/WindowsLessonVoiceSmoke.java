import com.deutschmeister.desktop.ExamVoiceCatalog;
import com.deutschmeister.desktop.VoiceRotation;
import com.deutschmeister.desktop.WindowsSpeech;
import java.nio.file.*;
import java.util.*;
import javax.sound.sampled.AudioSystem;

/** Runs in CI on the actual Windows distribution after packaging the offline engines. */
public class WindowsLessonVoiceSmoke {
    public static void main(String[] args) throws Exception {
        var catalog=ExamVoiceCatalog.INSTANCE;
        var rotation=VoiceRotation.INSTANCE;
        var voices=catalog.list();
        var options=rotation.options(WindowsSpeech.INSTANCE.voices());
        if (voices.size()!=30) throw new AssertionError("Expected 30 packaged German voices, got "+voices.size());
        var rendered=new HashSet<String>();
        for(var voice:voices){
            String key=catalog.key(voice);
            if(options.contains(key)!=catalog.usable(voice))throw new AssertionError(key);
            if(!catalog.usable(voice))continue;
            if(!key.equals(rotation.choose(key,options)))throw new AssertionError("Changed explicit voice");
            if(!Files.isRegularFile(catalog.demo(voice)))throw new AssertionError("No demo");
            if(!rendered.add(voice.getFamily()))continue;
            var file=Files.createTempFile("dm-satz-",".wav");
            try{
                WindowsSpeech.INSTANCE.synthesize("Wegen der Lieferverzögerung müssen wir den Termin verschieben.",key,file,0.9);
                try(var audio=AudioSystem.getAudioInputStream(file.toFile())){
                    if(audio.getFrameLength()<audio.getFormat().getFrameRate())throw new AssertionError("Short German audio");
                }
            }finally{Files.deleteIfExists(file);}
        }
        System.out.println("PASS "+voices.size()+" catalog voices, generated lesson speech using "+rendered);
    }
}
