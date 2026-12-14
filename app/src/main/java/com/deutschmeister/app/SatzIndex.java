package com.deutschmeister.app;
import java.text.BreakIterator;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;
/** Comparison keys only. Original spelling is never modified. */
final class SatzIndex {
    static String key(String s){return Normalizer.normalize(s==null?"":s,Normalizer.Form.NFC).toLowerCase(Locale.GERMAN).replaceAll("[^\\p{L}\\p{M}\\p{N}]+"," ").trim();}
    static List<String> split(String text){List<String> out=new ArrayList<>();if(text==null)return out;for(String para:text.split("\\R\\s*\\R")){BreakIterator it=BreakIterator.getSentenceInstance(Locale.GERMAN);it.setText(para);for(int a=it.first(),b=it.next();b!=BreakIterator.DONE;a=b,b=it.next()){String s=para.substring(a,b).replaceAll("\\s+"," ").trim();String k=key(s);if(!k.isEmpty()&&k.split(" ").length>=2&&s.length()<=3000)out.add(s);}}return out;}
}
