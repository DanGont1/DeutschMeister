import com.deutschmeister.core.*;
import java.util.*;
public class DictationCoreTest {
  static int checks;
  static void eq(Object a,Object b){checks++;if(!Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
  static void yes(boolean value){eq(value,true);}
  static String[] w(String x){return x.split("\\s+");}
  public static void main(String[] args) throws Exception {
    {
      java.io.File dir=java.nio.file.Files.createTempDirectory("studio").toFile();
      try{
        LearningOverview view=new LearningOverview(java.time.LocalDate.of(2026,12,29));
        view.add("BERUF","guided2_2026-12-29_DIKTAT_ms",190000);
        view.add("BERUF","log_2026-12-29_DIKTAT_min",3);
        view.add("A1_A2","log_2026-12-29_DIKTAT_min",2);
        view.add("","seconds_A1_A2_2026-12-28_FORUM",60);
        view.add("","seconds_2026-11-29_FORUM",120);
        view.add("","seconds_2026-12-30_FORUM",600);
        eq(view.minutes(0),5L);eq(view.minutes(1),1L);eq(view.activeDays(),2);
        eq(view.monthMinutes(),6L);eq(view.xp(),8L);
        LearningOverview streak=new LearningOverview(java.time.LocalDate.of(2026,12,29));
        for(int i=1;i<=20;i++){
          streak.add("",String.format(Locale.ROOT,"seconds_2026-12-%02d_WORDS",i),60);
          if(i==5)eq(streak.medal(),"Bronze");
          if(i==10)eq(streak.medal(),"Silber");
          if(i==20)eq(streak.medal(),"Gold");
        }
        eq(SentenceStudio.readTheme(dir),2);yes(SentenceStudio.saveTheme(dir,0));
        yes(!SentenceStudio.saveTheme(dir,3));eq(SentenceStudio.readTheme(dir),0);
        String script="Ich finde, dass das hilft. Vielen Dank!";
        SentenceStudio a=new SentenceStudio(dir,"FORUM",script);
        eq(a.count(),2);eq(a.level(),1);eq(a.xp(),0);
        a.edit("Ich finde dass das hilft.");a.act();
        eq(a.state(),SentenceStudio.RETRY);
        eq(a.feedback().color(9),InlineReview.WRONG);
        yes(a.help().contains("Komma"));yes(a.theme(1));
        a=new SentenceStudio(dir,"FORUM",script);
        eq(a.state(),SentenceStudio.RETRY);eq(a.draft(),"Ich finde dass das hilft.");
        eq(a.correctionOffset(),9);a.correct();eq(a.state(),SentenceStudio.IDLE);
        a.edit(a.expected());a.act();eq(a.state(),SentenceStudio.RIGHT);eq(a.xp(),10);
        a.act();eq(a.index(),1);eq(a.draft(),"");a.edit("Vielen");
        a=new SentenceStudio(dir,"FORUM",script);eq(a.index(),1);eq(a.draft(),"Vielen");
        a.edit("Vielen Dank!");a.act();a.act();eq(a.xp(),25);view.readStudio(dir);eq(view.xp(),33L);
        eq(a.state(),SentenceStudio.DONE);eq(a.assembled(),script);
        a.act();a.edit(a.expected());a.act();eq(a.xp(),25);view.readStudio(dir);eq(view.xp(),33L);
        for(String module:List.of("DIKTAT","COMPLAINT","PRESENT")){
          SentenceStudio b=new SentenceStudio(dir,module,script);
          eq(b.xp(),0);eq(b.theme(),1);eq(b.index(),0);
          b.edit("Ich finde, dass das hilft");b.act();yes(b.help().contains("Punkt"));
        }
        for(int i=0;i<9;i++){
          SentenceStudio c=new SentenceStudio(dir,"FORUM","Guten Tag Nummer "+i+"!");
          c.edit(c.expected());c.act();yes(!c.failed());
        }
        eq(new SentenceStudio(dir,"FORUM",script).level(),2);
        for(int cat=0;cat<3;cat++)for(String[] row:com.deutschmeister.app.SharedStudy.writing(cat)){
          SentenceStudio m=new SentenceStudio(dir,"PRESENT",row[2]);
          yes(m.count()>0);yes(!m.expected().isEmpty());
        }
      }finally{
        try(var paths=java.nio.file.Files.walk(dir.toPath())){
          paths.sorted(Comparator.reverseOrder()).forEach(path->path.toFile().delete());
        }
      }
    }
    {
      Set<String> scripts=new HashSet<>();
      for(int l=0;l<4;l++)for(int t=0;t<10;t++)for(int n=0;n<25;n++){
        int id=BerufDiktat.id(l,t,n);
        eq(BerufDiktat.level(id),l);
        eq(BerufDiktat.topic(id),t);
        String script=BerufDiktat.script(id);
        yes(scripts.add(script));
        yes(!script.contains("@")&&!script.contains("|"));
        eq(Dw.sentences(script).size(),10);
        eq(new HashSet<>(Dw.sentences(script)).size(),10);
        yes(BerufDiktat.title(id).startsWith(BerufDiktat.LEVELS[l]));
        if(l>0)yes(script.length()>BerufDiktat.script(BerufDiktat.id(0,t,n)).length());
      }
      eq(scripts.size(),1000);
      java.io.File home=java.nio.file.Files.createTempDirectory("diktat-test").toFile();
      try{
        DiktatProgress store=new DiktatProgress(home);
        eq(store.last(),-1);
        var first=store.open(0);
        first.draft="Änderung\nStraße, fünfundzwanzig €";first.sentence=8;
        first.automatic=true;first.repeats=3;
        yes(first.save());
        first.draft+=".";yes(first.save());
        var other=store.open(999);
        eq(other.draft,"");other.draft="Dienstschluss";yes(other.save());
        var restart=new DiktatProgress(home);
        eq(restart.last(),999);
        eq(restart.open(999).draft,other.draft);
        var resume=restart.open(0);
        eq(resume.draft,first.draft);eq(resume.sentence,8);
        eq(resume.script,first.script);yes(resume.automatic);eq(resume.repeats,3);
        yes(resume.save());eq(new DiktatProgress(home).last(),0);
      }finally{
        try(var paths=java.nio.file.Files.walk(home.toPath())){
          paths.sorted(Comparator.reverseOrder()).forEach(path->path.toFile().delete());
        }
      }
    }
    {
      String expected="Ich habe den Fehler.";
      InlineReview review=new InlineReview("Ich habe den Fehlar.",expected,1);
      eq(review.color(0),InlineReview.ORIGINAL);
      eq(review.color(17),InlineReview.WRONG);
      review.change(0,0,"i",true);
      eq(review.color(0),InlineReview.WRONG);
      for(int i=0;i<expected.length();i++){
        review.change(i,0,expected.substring(i,i+1),true);
        eq(review.color(i),InlineReview.RETYPED);
        eq(review.complete(),i==expected.length()-1);
      }
      eq(review.text(),expected);
      review.change(15,1,"",false);
      yes(review.missing(15));
      review.change(15,0,"h",true);
      yes(review.complete());
      InlineReview extra=new InlineReview("Die Türe ist zu.","Die Tür ist zu.",1);
      extra.change(7,0," ",true);
      eq(extra.text(),"Die Tür ist zu.");
      eq(extra.color(8),InlineReview.ORIGINAL);
      eq(new InlineReview("m ax","Max",2).color(0),InlineReview.ORIGINAL);
      eq(new InlineReview("012 34","01234",3).color(3),InlineReview.ORIGINAL);
      String article=(expected+" ").repeat(150);
      InlineReview partial=new InlineReview(article,article+"Weiter.",1);
      yes(partial.missing(article.length()));
      eq(partial.color(2100),InlineReview.ORIGINAL);
    }
    eq(DictationText.teacherGroups("Ich habe heute mit meinem Chef gesprochen.",3),
       List.of("Ich habe heute","mit meinem Chef","gesprochen. Punkt."));
    eq(DictationText.teacherGroups("Das ist gut. Weiter geht es! Wirklich?",2),
       List.of("Das ist","gut. Punkt.","Weiter geht","es!","Wirklich?"));
    eq(DictationText.teacherGroups("Dr. Müller kommt am 10. Mai.",2),
       List.of("Dr. Müller","kommt am","10. Mai. Punkt."));
    eq(DictationText.teacherGroups("„Guten Morgen.“\nEs kostet 2,50 Euro",3),
       List.of("„Guten Morgen.“ Punkt.","Es kostet 2,50","Euro"));
    eq(DictationText.teacherGroups("Das ist z. B. möglich.",3),List.of("Das ist z.B.","möglich. Punkt."));
    eq(DictationText.teacherGroups("Alles klar .",2),List.of("Alles klar. Punkt."));
    eq(DictationText.teacherGroups("  ",2),List.of());
    eq(DictationText.teacherPlayback("Das ist gut. Weiter geht es! Wirklich?",2),
       List.of("Das ist","gut. Punkt.","Das ist gut.","Weiter geht","es!","Weiter geht es!","Wirklich?","Wirklich?"));
    eq(DictationText.teacherPlayback("Dr. Müller kommt am 10. Mai.",3),
       List.of("Dr. Müller kommt","am 10. Mai. Punkt.","Dr. Müller kommt am 10. Mai."));
    eq(DictationText.teacherPlayback("Alles klar.",DictationText.WHOLE_SENTENCE),List.of("Alles klar. Punkt."));
    eq(DictationText.teacherPlayback("  ",5),List.of());
    for(int sec=0;sec<=31;sec++)eq(DictationText.teacherPause(sec),Math.max(1,Math.min(30,sec)));
    {
      String sentence="Ich habe heute mit meinem Chef gesprochen.";
      eq(DictationText.teacherGroups(sentence,5),List.of("Ich habe heute mit meinem","Chef gesprochen. Punkt."));
      eq(DictationText.teacherGroups(sentence,10),List.of(sentence+" Punkt."));
      String longLine="Eins zwei drei vier fünf sechs sieben acht neun zehn elf zwölf dreizehn vierzehn fünfzehn sechzehn siebzehn.";
      String[] wordsForTeacher=longLine.split(" ");
      for(int size=1;size<=15;size++){
        List<String> groups=DictationText.teacherGroups(longLine+" Und jetzt?",size);
        int n=(wordsForTeacher.length+size-1)/size;
        List<String> playback=DictationText.teacherPlayback(longLine,size);
        eq(playback.size(),n+1);
        eq(playback.subList(0,n),groups.subList(0,n));
        eq(playback.get(n),longLine);
        eq(groups.size(),n+(size==1?2:1));
        for(int i=0;i<n;i++){
          String part=String.join(" ",Arrays.copyOfRange(wordsForTeacher,i*size,Math.min((i+1)*size,17)));
          eq(groups.get(i),part+(i==n-1?" Punkt.":""));
        }
      }
      eq(DictationText.teacherGroups(longLine+" Und jetzt?",DictationText.WHOLE_SENTENCE),
         List.of(longLine+" Punkt.","Und jetzt?"));
      eq(DictationText.teacherSizeLabel(1),"1 Wort");
      eq(DictationText.teacherSizeLabel(15),"15 Wörter");
      eq(DictationText.teacherSizeLabel(DictationText.WHOLE_SENTENCE),"Ganzer Satz");
    }
    {
      String attempt="Ich habe gesten mit mein Chef gesprochen";
      String model="Ich habe gestern mit meinem Chef gesprochen.\nDanach ging ich nach Hause.";
      InlineReview guide=InlineReview.guided(attempt,model,1);
      eq(guide.text(),model);
      eq(guide.answer(),attempt);
      for(int i=0;i<model.length();i++){
        boolean red=i==model.indexOf("rn")||i==model.indexOf("em Chef")||
                    i==model.indexOf("em Chef")+1||i>=model.indexOf('.');
        eq(guide.color(i),red?InlineReview.WRONG:InlineReview.ORIGINAL);
      }
      guide.change(0,0,"X",true);
      eq(guide.color(0),InlineReview.WRONG);
      for(int i=0;i<model.length();i++){
        guide.change(i,0,model.substring(i,i+1),true);
        eq(guide.color(i),InlineReview.RETYPED);
        eq(guide.answer(),i==model.length()-1?model:attempt);
      }
      yes(guide.complete());
      InlineReview letter=InlineReview.guided("Sehr geerte Damen und Herren","Sehr geehrte Damen und Herren,",0);
      eq(letter.color(8),InlineReview.WRONG);
      eq(letter.color(letter.text().length()-1),InlineReview.WRONG);
      InlineReview forum=InlineReview.guided("Ich denke dass es hilft","Ich denke, dass es hilft.",0);
      eq(forum.color(9),InlineReview.WRONG);
      eq(forum.color(11),InlineReview.ORIGINAL);
      eq(forum.color(24),InlineReview.WRONG);
      InlineReview talk=InlineReview.guided("Guten Tag.","Guten Tag. Heute spreche ich über meine Arbeit.",0);
      eq(talk.color(9),InlineReview.ORIGINAL);
      eq(talk.color(11),InlineReview.WRONG);
      InlineReview news=InlineReview.guided("Trump","Trump und Eisenkot. ".repeat(215),1);
      eq(news.color(0),InlineReview.ORIGINAL);
      eq(news.color(6),InlineReview.WRONG);
      eq(news.color(4298),InlineReview.WRONG);
      eq(news.text().length(),4300);
      InlineReview keyboard=InlineReview.guided("Ic","Ich.",1);
      eq(keyboard.change(0,0,"I",true),1);
      eq(keyboard.change(0,1,"Ic",true),1);
      eq(keyboard.text(),"Ich.");
      eq(keyboard.color(1),InlineReview.RETYPED);
      eq(keyboard.color(2),InlineReview.WRONG);
      keyboard.change(1,1,"",true);
      eq(keyboard.change(1,0,"c",true),0);
      eq(keyboard.text(),"Ich.");
      keyboard.change(2,0,"h.",true);
      yes(keyboard.complete());
      InlineReview umlaut=InlineReview.guided("Gruse","Grüße!",0);
      eq(umlaut.color(2),InlineReview.WRONG);
      eq(umlaut.color(3),InlineReview.WRONG);
      eq(umlaut.color(4),InlineReview.ORIGINAL);
      eq(umlaut.color(5),InlineReview.WRONG);
    }
    java.io.File dir=java.nio.file.Files.createTempDirectory("dw-cards").toFile();
    Dw.Cards cards=new Dw.Cards(dir);
    String term="in Betracht ziehen";
    String line="Wir sollten das in Betracht ziehen.";
    yes(cards.add(term,line).startsWith("Gespeichert"));
    yes(cards.add(" IN  Betracht ziehen ",line).startsWith("Bereits"));
    cards=new Dw.Cards(dir);
    eq(cards.due(),Collections.singletonList(term));
    eq(cards.prompt(term).contains(term),false);
    yes(cards.prompt(term).contains("Wir sollten das […]"));
    cards.rate(term,false);
    yes(new Dw.Cards(dir).due().contains(term));
    cards.rate(term,true);
    yes(new Dw.Cards(dir).due().isEmpty());
    yes(cards.add("",line).startsWith("Bitte"));
    yes(Dw.check("Wir arbeiten","Wir arbeiten").contains("Richtig"));
    yes(Dw.check("Wir arbeiten","Wir arbeiten heute").contains("[heute]"));
    eq(Dw.sentences("Titel\nIch bin hier. Wir gehen jetzt!"),Arrays.asList("Titel","Ich bin hier.","Wir gehen jetzt!"));
    for(int count=1;count<=4;count++){
        Dw.Sequence seq=new Dw.Sequence(47,0);
        for(int i=0;i<47;i++)for(int pass=0;pass<count;pass++){
            eq(seq.index,i);
            eq(seq.completed(count),pass+1<count?1700:i<46?5000:-1);
        }
    }
    for(int position:new int[]{0,1,2,7}){
        Dw.Sequence manual=new Dw.Sequence(8,position);
        for(int pass=1;pass<4;pass++)eq(manual.afterPlayback(4,false,false),1700);
        eq(manual.afterPlayback(4,false,false),position==7?-1:Dw.Sequence.HOLD);
        eq(manual.index,position);
        for(int extra=0;extra<10;extra++){
            eq(manual.afterPlayback(4,true,true),Dw.Sequence.HOLD);
            eq(manual.index,position);
            eq(manual.played,0);
        }
        eq(manual.afterPlayback(1,true,false),position==7?-1:5000);
        eq(manual.index,Math.min(position+1,7));
    }
    Dw.Sequence resume=new Dw.Sequence(8,6);
    eq(resume.completed(2),1700);
    eq(resume.completed(2),5000);
    eq(resume.index,7);
    eq(Dw.time(557),"09:17");
    eq(Practice.diff("Meine Lösung","Anderes Beispiel",0).stream().anyMatch(m->m.color<0),false);
    yes(Practice.diff("Fehler","richtig",1).stream().anyMatch(m->m.color<0));
    eq(Dw.sections.length,2);
    eq(Dw.portions("A\n\nB").length,2);
    Dw.Lesson online=new Dw.Lesson("Der Betrieb organisiert eine Fortbildung für neue Mitarbeiter.");
    online.parseTest("\"selectionType\":\"MULTIPLE\",\"alternativeText\":\"Der Betrieb bietet eine Fortbildung an.\",\"isCorrect\":true,\"alternativeText\":\"Es findet kein Kurs statt.\",\"isCorrect\":false");
    online.fallback();
    eq(online.generated,false);
    eq(online.test.size(),2);
    eq(online.grade(Arrays.asList("Ja","Nein")),"2 / 2 richtig");
    yes(online.grade(Arrays.asList("Nein","Nein")).contains("→ Ja"));
    Dw.Lesson localQuiz=new Dw.Lesson(online.script);
    localQuiz.fallback();
    yes(localQuiz.generated);
    eq(localQuiz.solution(0),"Betrieb");
    eq(localQuiz.grade(Collections.singletonList("betrieb")),"1 / 1 richtig");
    java.nio.file.Files.delete(new java.io.File(dir,"dw-beruf.properties").toPath());
    java.nio.file.Files.delete(dir.toPath());
    for(int day=0;day<5;day++){
      BerufWeek week=new BerufWeek(day,0,null);
      int saved=0,questions=0;
      Set<String> prompts=new HashSet<>();
      while(!week.complete()){
        int phase=week.step;
        if(phase==0)yes(week.parts().size()>=4&&!week.passage().contains("A:"));
        if(phase==6)yes(week.parts().size()>=6&&week.passage().contains("B:"));
        if(week.question()){
          questions++;
          yes(prompts.add(week.prompt()));
          yes(!week.reference().isEmpty());
        }
        if(phase!=6){
          yes(!week.check(""));
          week.next();eq(week.step,phase);
          yes(week.check("Versuch"));
          week.edit();yes(!week.reviewed);
          week.check(week.reference());
        }
        week.next();eq(week.step,phase+1);
        if(phase!=6)saved=week.checkpoint(saved);
      }
      eq(saved,17);eq(questions,10);
      eq(new BerufWeek(day,7,null).checkpoint(0),0);
    }
    for(int start:new int[]{0,6}){
      BerufWeek custom=new BerufWeek(0,start,new BerufWeek.Track("Text","Ein Beispiel.",null,null,false));
      for(int i=0;i<6;i++){custom.check("Meine Antwort");custom.next();}
      yes(custom.complete());
    }
    BerufWeek exam=new BerufWeek(5,6,new BerufWeek.Track("TELC","Text",null,null,true));
    exam.next();yes(exam.question()&&!exam.aiAllowed());
    String[] s=w("Ich habe die Gesamtschule nach der 10. Klasse beendet. Danach habe ich gearbeitet.");
    eq(DictationText.chunks(s,0,0).size(),2);
    yes(DictationText.format(s,true,true).contains("nach der zehnten Klasse"));
    yes(DictationText.format(s,false,true).contains("nach der 10. Klasse"));
    yes(DictationText.format(s,true,true).contains("\n\n2.  Danach"));
    eq(DictationText.chunks(w("Ich treffe Dr. Müller am 17. Dezember. Dann gehen wir."),0,0).size(),2);
    eq(DictationText.chunks(w("Wir nutzen z. B. ein Wörterbuch. Es hilft."),0,0).size(),2);
    eq(DictationText.chunks(w("Der Termin ist um 10.30 Uhr. Wir kommen."),0,0).size(),2);
    eq(DictationText.chunks(w("Ja. Nein. Gut."),0,0).size(),3);
    eq(DictationText.chunks(w("Dialog 1 Guten Morgen. Dialog 2 Guten Tag."),0,0).size(),2);
    eq(DictationText.chunks(w("Person A: Hallo! Person B: Guten Tag!"),0,0).size(),2);
    yes(DictationText.format(w("Dialog 1 Hallo. Dialog 2 Guten Tag."),true,true).contains("Dialog 2"));
    yes(DictationText.format(w("Ich zahle 25 Euro und arbeite 3 Jahre."),true,false).contains("fünfundzwanzig Euro und arbeite drei Jahre."));
    eq(DictationText.displayWord(w("Ich komme um 10 Uhr"),3,true),"zehn");
    eq(DictationText.displayWord(w("im 2. Stock"),1,true),"zweiten");
    eq(DictationText.displayWord(w("die 10. Klasse"),1,true),"zehnte");
    eq(DictationText.displayWord(w("im Jahr 2026"),2,true),"2026");
    eq(DictationText.alignmentKey("10.",true),DictationText.alignmentKey("zehnten",false));
    eq(DictationText.alignmentKey("25",false),DictationText.alignmentKey("fünfundzwanzig",false));
    eq(DictationText.alignmentKey("Hallo!",false),"hallo");
    int[][] t={{100,400},{500,800},{1000,1300},{1500,1800}};
    int[] a=AudioBounds.segment(t,1,3,2000,500);yes(a[0]<500);yes(a[1]>1300);yes(a[0]>=0);yes(a[1]<=2000);
    eq(AudioBounds.segment(t,0,1,2000,500)[0],0);
    eq(AudioBounds.segment(t,3,4,2000,500)[1],2000);
    for(com.deutschmeister.core.StudyLevel route:com.deutschmeister.core.StudyLevel.categories())for(int budget:new int[]{30,90,240,330,720}){
      String[][] plan=com.deutschmeister.app.SharedStudy.plan("2026-12-17","2026-12-17",budget,route.name());
      eq(Arrays.stream(plan).mapToInt(b->Integer.parseInt(b[2])).sum(),budget);
      yes(Arrays.stream(plan).allMatch(b->Integer.parseInt(b[2])>0));
      yes(Arrays.stream(plan).anyMatch(b->b[0].equals("DIKTAT")));
    }
    System.out.println("PASS: "+checks+" checks");
  }
}
