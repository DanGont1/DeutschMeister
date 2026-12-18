import com.deutschmeister.core.Practice;
import java.io.*;
import java.nio.file.*;
public class PracticeTest {
 static void ok(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  ok(Practice.clean("  Hallo\u00a0\t  Welt\u202f ").equals("Hallo Welt"));
  ok(Practice.clean(null).isEmpty());
  ok(Practice.diff("0176\u00a0458 9362","01764589362",3).get(0).color==1);
  ok(Practice.diff("Mu\u0308ller","Müller",2).get(0).color==1);
  ok(Practice.diff("01764589367","01764589362",3).stream().anyMatch(x->x.text.equals("7")&&x.color<0));
  ok(Practice.diff("01764589362","01764589362",3).get(0).color==1);
  ok(Practice.diff("",null,3).get(0).color==0);
  var home=Files.createTempDirectory("dm").toFile();
  for(String level:new String[]{"A1_A2","B1_B2","BERUF"})for(String k:Practice.IDS){
   var p=new Practice(home,level,k);ok(p.list().isEmpty());var item=p.save("Satz","","Ich   lerne.",null);ok(p.list().size()==1&&!item.date.isEmpty());
   try{p.save("Andere",""," ich LERNE. ",null);throw new AssertionError();}catch(IOException e){ok(e.getMessage().contains("vorhanden"));}
   File a=File.createTempFile("old",".mp3",home);Files.write(a.toPath(),new byte[]{1,2,3});var f=p.save("Audio","","",a);a.delete();ok(f.audio.length()==3);
   try{p.save("Renamed","","",f.audio);throw new AssertionError();}catch(IOException e){ok(e.getMessage().contains("vorhanden"));}
  }
  ok(Practice.diff("0176 45-62","01764562",3).get(0).color==1);
  ok(Practice.diff("Muler","Müller",2).stream().anyMatch(x->x.text.contains("[ü]")));
  ok(Practice.diff("01764532","01764562",3).stream().anyMatch(x->x.text.equals("3")&&x.color<0));
  ok(Practice.diff("Ich lerne.","Ich lerne Deutsch.",1).stream().anyMatch(x->x.text.contains("[Deutsch]")));
  ok(Practice.diff("abc","",1).get(0).color==0);
  ok(Practice.diff("Danke","Vielen Dank",0).get(0).color==0);
  ok(Practice.diff("Ich gehe.","Ich gehe.",1).get(0).color==1);
  System.out.println("45 scopes, normalized duplicates, audio persistence, comparisons OK");
 }
}
