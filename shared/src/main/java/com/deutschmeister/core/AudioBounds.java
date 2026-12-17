package com.deutschmeister.core;

/** Shared media-clock boundaries in milliseconds. Tolerate approximate ASR timestamps. */
public final class AudioBounds {
    private AudioBounds() {}
    public static int[] segment(int[][] times,int first,int end,int duration,int padding){
        if(duration<=0||times==null||first<0||end<=first||end>times.length)return new int[]{0,Math.max(0,duration)};
        int a=times[first][0],b=times[end-1][1];
        int lo=Math.max(0,a-padding),hi=Math.min(duration,b+padding);
        // Avoid pulling a whole neighboring word in when there is a measured gap.
        // Permit limited overlap for inaccurate speech recognition boundaries.
        int overlap=Math.min(450,Math.max(80,padding/2));
        if(first>0){int prev=times[first-1][1];if(prev<=a)lo=Math.max(lo,Math.min(a,prev-overlap));}
        if(end<times.length){int next=times[end][0];if(next>=b)hi=Math.min(hi,Math.max(b,next+overlap));}
        lo=Math.max(0,Math.min(duration-1,lo));hi=Math.max(lo+1,Math.min(duration,hi));
        return new int[]{lo,hi};
    }
}
