package com.deutschmeister.core;
import java.util.*;
/** Segment widths never exceed the daily target; history is supplied by each existing plan store. */
public final class StudyProgress {
    private StudyProgress(){}
    public static long[] segments(long target,long[] observed){
        long[] result=new long[observed.length+1];long left=Math.max(0,target);
        for(int i=0;i<observed.length;i++){result[i]=Math.min(left,Math.max(0,observed[i]));left-=result[i];}
        result[observed.length]=left;return result;
    }
}
