import com.deutschmeister.core.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public class IntroLibraryTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  check(Practice.diff("m Ü l L e r","Müller",2).get(0).color==1);
  check(Practice.diff("müller 01 76 8","Müller 01768",4).get(0).color==1);
  check(Practice.diff("müller 01 76 9","Müller 01768",4).get(0).color<0);
  check(Practice.diff("Muller","Müller",2).get(0).color<0);
  check(Practice.diff("017 6 45 67","01764567",3).get(0).color==1);
  check(Practice.diff("fahrplan","Fahrplan",1).get(0).color<0);
  check(ExerciseFeedback.phone("0176\u202f45 67","01764567",true)==ExerciseFeedback.CORRECT);
  File a=Files.createTempDirectory("a").toFile(),b=Files.createTempDirectory("b").toFile();
  File local=Files.createTempDirectory("editor").toFile();
  Practice current=new Practice(local,"B1_B2","DIKTAT");
  String sample="Ich bin hier. Wir verschieben die Lieferung, weil mehrere Bauteile fehlen.\nHallo!";
  current.classify(sample);
  check(new Practice(local,"A1_A2","DIKTAT").list().get(0).title.startsWith("[A1]"));
  check(new Practice(local,"BERUF","DIKTAT").list().get(0).title.startsWith("[B2 Beruf]"));
  check(current.list().get(0).title.startsWith("[Offen]"));
  check(current.classify(sample).endsWith("· 3"));
  File clip=new File(local,"clip.mp4");
  Files.write(clip.toPath(),new byte[]{7,8,9});
  Practice.Item video=current.save("Film","","",clip);
  check(video.isVideo()&&Files.mismatch(clip.toPath(),video.audio.toPath())==-1);
  check(current.list().stream().anyMatch(Practice.Item::isVideo));
  try{SharedLibrary.exportItem(new ByteArrayOutputStream(),"B1_B2","DIKTAT",video);throw new AssertionError();}
  catch(IOException expected){check(expected.getMessage().contains("Videos"));}
  File sound=new File(a,"sound.mp3");Files.write(sound.toPath(),new byte[]{1,2,3});
  for(StudyLevel level:StudyLevel.categories())for(String module:Practice.IDS){
   String l=level.name();
   Practice p=new Practice(a,l,module),q=new Practice(b,l,module);
   check(q.list().isEmpty());
   check(p.addLines("Hallo!\nHallo!\n\nGuten Tag!").startsWith("2 gespeichert · 1"));
   p.save("Audio","Test","Hallo",sound);
   for(Practice.Item item:p.list()){
    ByteArrayOutputStream bytes=new ByteArrayOutputStream();
    SharedLibrary.exportItem(bytes,l,module,item);
    check(SharedLibrary.install(b,new ByteArrayInputStream(bytes.toByteArray())));
    check(!SharedLibrary.install(b,new ByteArrayInputStream(bytes.toByteArray())));
    if(args.length>0&&module.equals("GRAMMAR")&&item.audio!=null)Files.write(Path.of(args[0],SharedLibrary.filename(l,module,item)),bytes.toByteArray());
   }
   check(q.list().size()==3);
   for(Practice.Item item:q.list())if(item.audio!=null)check(Files.mismatch(sound.toPath(),item.audio.toPath())==-1);
  }
  try{SharedLibrary.install(b,new ByteArrayInputStream(new byte[5]));throw new AssertionError();}catch(IOException ok){}
  System.out.println("PASS: names, numbers, dictation, lines, 45 level/module combinations, export/import, duplicate and malformed packages");
 }
}
