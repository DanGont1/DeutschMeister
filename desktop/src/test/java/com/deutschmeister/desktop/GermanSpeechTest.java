package com.deutschmeister.desktop;

import com.deutschmeister.core.DictationText;
import com.deutschmeister.core.Dw;
import java.io.StringReader;
import java.util.List;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import org.xml.sax.InputSource;

/** Offline checks. No Azure resource or connection required. */
public final class GermanSpeechTest {
    private static int checks;
    private static void check(boolean value) {
        if(!value)throw new AssertionError("Check "+checks);
        checks++;
    }
    public static void main(String[] args) throws Exception {
        var all=GermanSpeech.names(true);
        var regular=GermanSpeech.names(false);
        check(all.size()==10 && Set.copyOf(all).size()==10);
        check(regular.size()==8 && regular.stream().noneMatch(GermanSpeech::hd));
        check(!GermanSpeech.validRegion("evil.example/"));
        check(!GermanSpeech.validRegion("west\\@test"));
        check(GermanSpeech.validRegion("germanywestcentral"));
        for(String name:all){
            String phrase="Schöne Grüße & 5 < 10. ÄÖÜ!";
            String xml=GermanSpeech.ssml(name,phrase,0.75);
            var document=DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new InputSource(new StringReader(xml)));
            var voice=document.getElementsByTagName("voice").item(0);
            check(voice.getTextContent().equals(phrase));
            check(voice.getAttributes().getNamedItem("name").getNodeValue().startsWith("de-DE-"));
            check(GermanSpeech.hd(name)?!xml.contains("prosody"):xml.contains("-25%"));
            var request=GermanSpeech.request("westeurope","x".repeat(32),xml);
            check(request.uri().toString().equals("https://westeurope.tts.speech.microsoft.com/cognitiveservices/v1"));
            check(request.headers().firstValue("X-Microsoft-OutputFormat").orElseThrow().equals("riff-24khz-16bit-mono-pcm"));
        }
        check(GermanSpeech.at(List.of(),20).isEmpty());
        check(GermanSpeech.restore("auto","auto",null,all).isEmpty());
        check(GermanSpeech.restore(all.get(3),"auto",null,all).equals(List.of(all.get(3))));
        check(GermanSpeech.restore("unavailable","auto",null,all).isEmpty());
        check(GermanSpeech.restore("auto","auto",all.get(0)+"\n"+all.get(1),regular).isEmpty());
        for(int size:new int[]{1,3,4,10}){
            var selected=all.subList(0,size);
            String stored=String.join("\n",selected);
            var reloaded=GermanSpeech.restore("auto","auto",stored,all.reversed());
            check(reloaded.equals(selected));
            var seq=new Dw.Sequence(43,0);
            for(int i=0;i<42;i++){
                String speaker=selected.get(i%size);
                for(int r=0;r<4;r++){
                    check(seq.index==i);
                    for(var group:DictationText.teacherGroups("Ich habe heute mit meinem Chef gesprochen.",2))
                        check(speaker.equals(GermanSpeech.at(reloaded,seq.index)));
                    seq.afterPlayback(4,false,false);
                }
                check(seq.afterPlayback(4,false,true)==Dw.Sequence.HOLD);
                check(speaker.equals(GermanSpeech.at(reloaded,seq.index)));
                seq.afterPlayback(1,true,false);
                check(seq.index==i+1);
            }
        }
        System.out.println("PASS "+checks+" voice checks");
    }
}
