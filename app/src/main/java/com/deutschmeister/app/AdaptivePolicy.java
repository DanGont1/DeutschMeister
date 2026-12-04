package com.deutschmeister.app;
/** Two independently submitted written answers per session determine a family transition. */
public final class AdaptivePolicy {
    private AdaptivePolicy(){}
    public static final class Result { public final int stage,wins,fail,days; Result(int s,int w,int f,int d){stage=s;wins=w;fail=f;days=d;} }
    public static Result next(int stage,int max,int wins,int fail,boolean good){
        max=Math.max(0,max);stage=Math.max(0,Math.min(stage,max));
        if(!good){int f=Math.min(2,Math.max(0,fail)+1);return new Result(f>=2?Math.max(0,stage-1):stage,0,f>=2?0:f,0);}
        if(stage<max)return new Result(stage+1,0,0,0);
        int w=Math.min(5,Math.max(0,wins)+1);int[] days={0,1,3,7,14,30};return new Result(stage,w,0,days[w]);
    }
}
