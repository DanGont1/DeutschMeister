package com.deutschmeister.desktop;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.nio.charset.StandardCharsets;

/** Windows only. Explicit allowlist for the Azure REST endpoint and voice names. */
public final class GermanSpeech {
    private GermanSpeech(){}
    private static final String PREFIX="Microsoft Azure · ";
    private static final Map<String,String> ids=new LinkedHashMap<>();
    static {
        for(String name:List.of("Florian","Seraphina")){
            ids.put(PREFIX+name+" Dragon HD Latest","de-DE-"+name+":DragonHDLatestNeural");
            ids.put(PREFIX+name+" Multilingual","de-DE-"+name+"MultilingualNeural");
        }
        for(String name:List.of("Conrad","Bernd","Christoph","Amala","Elke","Katja"))
            ids.put(PREFIX+name,"de-DE-"+name+"Neural");
    }
    public static boolean online(String name){return ids.containsKey(name);}
    public static boolean hd(String name){return ids.getOrDefault(name,"").contains(":DragonHD");}
    public static List<String> names(boolean hdAllowed){
        return ids.keySet().stream().filter(n->hdAllowed||!hd(n)).toList();
    }
    // Keep saved order even if Windows enumerates voices in a different order.
    // Failing closed avoids substituting another speaker or using the cloud by default.
    public static List<String> restore(String choice,String auto,String saved,List<String> available){
        if(!choice.equals(auto))return available.contains(choice)?List.of(choice):List.of();
        if(saved==null){
            List<String> local=available.stream().filter(v->!online(v)).distinct().toList();
            List<String> piper=local.stream().filter(v->v.startsWith("Piper · ")).toList();
            return piper.isEmpty()?local:piper;
        }
        List<String> pool=Arrays.stream(saved.split("\n")).distinct().toList();
        return available.containsAll(pool)?pool:List.of();
    }
    public static String at(List<String> pool,int index){
        return pool.isEmpty()?"":pool.get(Math.floorMod(index,pool.size()));
    }
    public static boolean validRegion(String region){return region.matches("[a-z][a-z0-9]{1,39}");}
    public static String ssml(String voice,String text,double speed){
        if(!online(voice)||text.isBlank()||!(speed>=0.5&&speed<=2.0))throw new IllegalArgumentException("Stimme, Text oder Tempo ungültig");
        String body=text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
        if(speed!=1.0&&!hd(voice)){
            int delta=(int)Math.round(speed*100)-100;
            body="<prosody rate='"+(delta>=0?"+":"")+delta+"%'>"+body+"</prosody>";
        }
        return "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='de-DE'><voice name='"
            +ids.get(voice)+"'>"+body+"</voice></speak>";
    }
    static HttpRequest request(String region,String key,String body){
        if(!validRegion(region)||!key.matches("[a-zA-Z0-9._+/=-]{16,512}"))
            throw new IllegalArgumentException("Azure-Region oder Schlüssel ungültig");
        return HttpRequest.newBuilder(URI.create("https://"+region+".tts.speech.microsoft.com/cognitiveservices/v1"))
            .timeout(Duration.ofSeconds(45)).header("Ocp-Apim-Subscription-Key",key)
            .header("Content-Type","application/ssml+xml; charset=utf-8")
            .header("X-Microsoft-OutputFormat","riff-24khz-16bit-mono-pcm")
            .header("User-Agent","DeutschMeister-Windows")
            .POST(HttpRequest.BodyPublishers.ofString(body,StandardCharsets.UTF_8)).build();
    }
    private static class Transport {
        static final HttpClient CLIENT=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    }
    public static byte[] fetch(String region,String key,String body) throws IOException,InterruptedException{
        HttpResponse<byte[]> response=Transport.CLIENT.send(request(region,key,body),HttpResponse.BodyHandlers.ofByteArray());
        if(response.statusCode()!=200)throw new IOException(switch(response.statusCode()){
            case 401,403 -> "Azure: Schlüssel, Region und Tarif prüfen.";
            case 429 -> "Azure-Limit erreicht. Bitte später erneut versuchen.";
            case 400,404 -> "Azure: Stimme oder Text in dieser Region nicht verfügbar.";
            default -> "Azure Speech: HTTP "+response.statusCode();
        });
        byte[] wav=response.body();
        if(wav.length<=44||!new String(wav,0,4,StandardCharsets.US_ASCII).equals("RIFF")||
                !new String(wav,8,4,StandardCharsets.US_ASCII).equals("WAVE"))
            throw new IOException("Azure: ungültige Audiodatei.");
        return wav;
    }
}
