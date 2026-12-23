package com.deutschmeister.core;

import java.util.Arrays;

/** Per-editor comparison. All offsets are UTF-16 positions in the visible editor. */
public final class InlineReview {
    public static final int WRONG=-1, ORIGINAL=0, RETYPED=1;
    private static final int BLOCK=96;
    private final String reference;
    private final int mode;
    private String text;
    private boolean[] touched;
    private int[] target, gaps;
    private int errors, remaining;
    private final int[] costs=new int[(BLOCK+1)*(BLOCK+1)];

    public InlineReview(String answer,String expected,int mode){
        this.mode=mode;
        this.reference=normalize(expected,null);
        this.text=answer;
        touched=new boolean[text.length()];
        align();
    }
    // Project the first attempt onto the whole model. A missing character now
    // has its own editable position, even beyond the end of a partial transcript.
    private boolean[] originalMatches;
    private String attempt;
    public static InlineReview guided(String answer,String expected,int mode){
        InlineReview source=new InlineReview(answer,expected,mode);
        InlineReview view=new InlineReview(expected,expected,mode);
        view.attempt=answer;
        view.originalMatches=new boolean[view.reference.length()];
        for(int i=0;i<answer.length();i++){
            int pos=source.target[i];
            if(pos>=0&&source.color(i)==ORIGINAL)view.originalMatches[pos]=true;
        }
        view.recount();
        return view;
    }
    // Never submit the displayed model to grading, AI or autosave as a student's answer.
    public String answer(){return attempt==null||complete()?text:attempt;}
    public String text(){return text;}
    public int color(int i){
        if(target[i]==-1 || target[i]>=0 && fold(text.charAt(i))!=reference.charAt(target[i]))return WRONG;
        if(touched[i])return RETYPED;
        if(originalMatches!=null&&target[i]>=0&&!originalMatches[target[i]])return WRONG;
        return ORIGINAL;
    }
    public boolean missing(int offset){return gaps[offset]>0;}
    public boolean mark(int i){
        return missing(i)||(i==text.length()-1&&missing(text.length()))||
            (color(i)==WRONG&&fold(text.charAt(i))==' ');
    }
    public boolean complete(){return errors==0 && remaining==0 && !reference.isEmpty();}
    public String status(){
        if(complete())return "✓ Alles grün";
        if(originalMatches!=null)return "Rot: "+errors+" · Noch zu schreiben: "+remaining;
        int tail=gaps[text.length()];
        String result=errors==0?"Richtig":errors==tail?"Text unvollständig":"Abweichungen: "+(errors-tail);
        if(tail>0&&errors!=tail)result+=" · Ende fehlt";
        for(int i=0;i<text.length();i++)if(missing(i)){result+=" · Unterstrichen = Lücke";break;}
        return result+" · Noch zu schreiben: "+remaining;
    }
    private char fold(char c){
        if(Character.isWhitespace(c)||Character.isSpaceChar(c))return ' ';
        return mode==2||mode==4?Character.toLowerCase(c):c;
    }
    private String normalize(String s,int[] offsets){
        StringBuilder out=new StringBuilder();
        for(int i=0;i<s.length();i++){
            char c=fold(s.charAt(i));
            if(c==' '&&(mode>=2||out.length()==0||out.charAt(out.length()-1)==' '))continue;
            if((mode==3||mode==4)&&"()/.-".indexOf(c)>=0)continue;
            if(offsets!=null)offsets[out.length()]=i;
            out.append(c);
        }
        if(out.length()>0&&out.charAt(out.length()-1)==' ')out.setLength(out.length()-1);
        return out.toString();
    }
    // Return the additional old code units consumed in overwrite mode.
    // The IME may resend a composing prefix plus its new suffix in one edit.
    public int change(int start,int removed,String added,boolean overwrite){
        int end=start+removed;
        if(start<0||removed<0||end>text.length())throw new IllegalArgumentException();
        if(originalMatches!=null&&overwrite&&removed>0&&added.length()>removed
                &&text.regionMatches(start,added,0,removed)){
            return change(end,0,added.substring(removed),true);
        }
        if(originalMatches!=null&&overwrite&&removed==0&&start<text.length()&&!added.isEmpty()&&!missing(start)){
            // A keyboard may commit several characters together. Replace exactly
            // that many code points, without swallowing the next letter.
            int units=added.codePointCount(0,added.length());
            while(units-->0&&end<text.length())end+=Character.charCount(text.codePointAt(end));
        }else if(overwrite&&removed==0&&added.length()==1&&!Character.isSurrogate(added.charAt(0))
                &&start<text.length()&&!Character.isSurrogate(text.charAt(start))){
            char typed=fold(added.charAt(0));
            if(!missing(start)){
                int at=start;
                // When rewriting across an extra letter, consume it with the next
                // correct character instead of shifting the whole following word.
                while(at<text.length()&&target[at]==-1&&!missing(at))at++;
                if(at-start<=2&&at<text.length()&&!missing(at)&&target[at]>=0&&reference.charAt(target[at])==typed)
                    end=at+1;
                else if(target[start]!=-2||fold(text.charAt(start))==typed)end++;
            }
        }
        boolean[] next=new boolean[text.length()-(end-start)+added.length()];
        System.arraycopy(touched,0,next,0,start);
        Arrays.fill(next,start,start+added.length(),true);
        System.arraycopy(touched,end,next,start+added.length(),text.length()-end);
        touched=next;
        if(end-start==added.length()&&text.regionMatches(start,added,0,added.length())){
            recount();
        }else{
            text=text.substring(0,start)+added+text.substring(end);
            align();
        }
        return end-start-removed;
    }
    private void recount(){
        errors=remaining=0;
        for(int i=0;i<text.length();i++){
            errors+=gaps[i];remaining+=gaps[i];
            if(color(i)==WRONG)errors++;
            if(color(i)!=RETYPED&&target[i]!=-2)remaining++;
        }
        errors+=gaps[text.length()];remaining+=gaps[text.length()];
    }
    private void align(){
        int[] offsets=new int[text.length()+1];
        String a=normalize(text,offsets),b=reference;
        int n=a.length(),m=b.length();
        offsets[n]=text.length();
        target=new int[text.length()];Arrays.fill(target,-2);
        gaps=new int[text.length()+1];
        int i=0,j=0;
        while(i<n&&j<m){
            if(a.charAt(i)==b.charAt(j)){target[offsets[i++]]=j++;continue;}
            // Find a nearby exact anchor, then align only the differing region.
            // Bounded work and memory even for a long, partially dictated article.
            int x=Math.min(BLOCK,n-i),y=Math.min(BLOCK,m-j);
            int best=Integer.MAX_VALUE,maxX=x,maxY=y;
            for(int p=0;p<=maxX&&p<best&&i+p+6<=n;p++){
                int limit=Math.min(maxY,Math.min(best-p-1,m-j-6));
                for(int q=0;q<=limit;q++){
                    if(a.charAt(i+p)==b.charAt(j+q)&&a.regionMatches(i+p,b,j+q,6)){
                        best=p+q;x=p;y=q;break;
                    }
                }
            }
            if(best==Integer.MAX_VALUE&&x<y&&j+y<m)y=x;
            alignBlock(a,i,j,x,y,offsets);
            i+=x;j+=y;
        }
        while(i<n)target[offsets[i++]]=-1;
        gaps[text.length()]+=m-j;
        recount();
    }
    private void alignBlock(String a,int i,int j,int x,int y,int[] offsets){
        int stride=y+1;
        for(int p=0;p<=x;p++)costs[p*stride]=p;
        for(int q=0;q<=y;q++)costs[q]=q;
        for(int p=1;p<=x;p++)for(int q=1;q<=y;q++){
            int t=p*stride+q;
            int sub=a.charAt(i+p-1)==reference.charAt(j+q-1)?0:1;
            costs[t]=Math.min(costs[t-stride-1]+sub,1+Math.min(costs[t-1],costs[t-stride]));
        }
        while(x>0||y>0){
            int t=x*stride+y;
            if(x>0&&y>0&&costs[t]==costs[t-stride-1]+(a.charAt(i+x-1)==reference.charAt(j+y-1)?0:1)){
                target[offsets[i+ --x]]=j+ --y;
            }else if(x>0&&costs[t]==costs[t-stride]+1){
                target[offsets[i+ --x]]=-1;
            }else{gaps[offsets[i+x]]++;y--;}
        }
    }
}
