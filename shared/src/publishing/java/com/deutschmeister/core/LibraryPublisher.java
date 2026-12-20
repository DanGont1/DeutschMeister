package com.deutschmeister.core;

import java.io.*;
import java.util.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** One atomic, append-only commit against the exact branch seen at preview. */
public final class LibraryPublisher {
    private static final String REPO="DanGont1/DeutschMeister";
    private static final String API="/repos/"+REPO;
    private final String token;
    private final String head;
    public final List<Entry> entries;
    public final int existing, excluded;

    public static final class Entry {
        final String level,module,name;
        final Practice.Item item;
        Entry(String level,String module,Practice.Item item){
            this.level=level;this.module=module;this.item=item;
            name=SharedLibrary.filename(level,module,item);
        }
        public String toString(){
            return StudyLevel.valueOf(level).shortTitle()+" · "+Practice.label(module)+" · "+item.title+
                (item.audio==null?"":" · MP3");
        }
        public String details(){return toString()+"\n"+item.prompt+"\n"+item.answer;}
    }

    interface Body { void write(OutputStream out)throws Exception; }
    interface Transport { JSONObject call(String path,Body body)throws Exception; }
    private final Transport transport;

    public LibraryPublisher(File root,String key)throws Exception{
        this(root,key,null);
    }
    LibraryPublisher(File root,String key,Transport test)throws Exception{
        if(!key.matches("github_pat_[A-Za-z0-9_]{20,300}"))throw new IOException("Fine-grained GitHub-Token erforderlich.");
        token=key;
        transport=test==null?this::request:test;
        if(transport.call("/user",null).getLong("id")!=206102293L)
            throw new IOException("Nur für DanGont1.");
        JSONObject ref=transport.call(API+"/git/ref/heads/main",null);
        head=ref.getJSONObject("object").getString("sha");
        if(!head.matches("[0-9a-f]{40}"))throw new IOException("Ungültige Version");
        JSONObject tree=transport.call(API+"/git/trees/"+head+"?recursive=1",null);
        if(tree.getBoolean("truncated"))throw new IOException("Katalog unvollständig.");
        Set<String> published=new HashSet<>();
        JSONArray files=tree.getJSONArray("tree");
        for(int i=0;i<files.length();i++){
            String path=files.getJSONObject(i).getString("path");
            if(path.startsWith("library/"))published.add(path.substring(8));
        }
        int known=0,skip=0;
        List<Entry> fresh=new ArrayList<>();
        for(StudyLevel level:StudyLevel.categories())for(String module:Practice.IDS){
            for(Practice.Item item:new Practice(root,level.name(),module).list()){
                Entry e=new Entry(level.name(),module,item);
                if(published.contains(e.name)){known++;continue;}
                if(!item.id.matches("[a-f0-9]{64}")||item.isVideo()||
                   (item.audio!=null&&(!item.audio.isFile()||item.audio.length()>23000000))){skip++;continue;}
                fresh.add(e);
            }
        }
        existing=known;excluded=skip;entries=Collections.unmodifiableList(fresh);
    }
    public String summary(){
        return entries.size()+" neu · "+existing+" veröffentlicht · "+excluded+" nicht unterstützt";
    }
    private JSONObject request(String path,Body body)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL("https://api.github.com"+path).openConnection();
        c.setUseCaches(false);c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(15000);c.setReadTimeout(90000);
        c.setRequestProperty("User-Agent","DeutschMeister");
        c.setRequestProperty("Authorization","Bearer "+token);
        try{
            if(body!=null){
                c.setRequestMethod("POST");c.setDoOutput(true);c.setChunkedStreamingMode(65536);
                c.setRequestProperty("Content-Type","application/json");
                try(OutputStream out=new BufferedOutputStream(c.getOutputStream())){body.write(out);}
            }
            int code=c.getResponseCode();
            if(code!=200)throw new IOException("GitHub HTTP "+code+" · Berechtigungen prüfen und Vorschau erneuern.");
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){
                byte[] buf=new byte[16384];int n;
                while((n=in.read(buf))!=-1){
                    if(data.size()+n>16000000)throw new IOException("Katalog zu groß");
                    data.write(buf,0,n);
                }
            }
            return new JSONObject(data.toString("UTF-8"));
        }finally{c.disconnect();}
    }
    private static void write(OutputStream out,String s)throws IOException{
        out.write(s.getBytes(StandardCharsets.UTF_8));
    }
    public String publish(Collection<Entry> selection)throws Exception{
        Set<Entry> chosen=new LinkedHashSet<>(selection);
        if(chosen.isEmpty()||!new HashSet<>(entries).containsAll(chosen))throw new IOException("Auswahl prüfen.");
        long total=0;
        for(Entry e:chosen)if(e.item.audio!=null)total+=e.item.audio.length();
        if(total>50000000||chosen.size()>500)throw new IOException("Pro Schritt höchstens 500 Einträge und 50 MB Audio auswählen.");
        JSONObject response=transport.call("/graphql",out->{
            String query="mutation Publish($input:CreateCommitOnBranchInput!){createCommitOnBranch(input:$input){commit{oid}}}";
            write(out,"{\"query\":"+JSONObject.quote(query)+",\"variables\":{\"input\":{\"branch\":{\"repositoryNameWithOwner\":\""+REPO+
                "\",\"branchName\":\"main\"},\"expectedHeadOid\":\""+head+"\",\"message\":{\"headline\":\"Publish "+chosen.size()+
                " DeutschMeister exercises\"},\"fileChanges\":{\"additions\":[");
            boolean first=true;
            for(Entry e:chosen){
                if(!first)write(out,",");
                first=false;
                write(out,"{\"path\":\"library/"+e.name+"\",\"contents\":\"");
                // Finish each ZIP and Base64 block without closing the outer HTTP stream.
                OutputStream block=Base64.getEncoder().wrap(new FilterOutputStream(out){
                    public void write(byte[] b,int off,int len)throws IOException{out.write(b,off,len);}
                    public void close(){}
                });
                SharedLibrary.exportItem(block,e.level,e.module,e.item);
                write(out,"\"}");
            }
            write(out,"]}}}}");
        });
        if(response.has("errors")||response.isNull("data"))
            throw new IOException("GitHub hat die Veröffentlichung abgelehnt. Schreibrecht prüfen und Vorschau erneuern.");
        response.getJSONObject("data").getJSONObject("createCommitOnBranch").getJSONObject("commit").getString("oid");
        return chosen.size()+" veröffentlicht · Katalog wird aktualisiert.";
    }
}
