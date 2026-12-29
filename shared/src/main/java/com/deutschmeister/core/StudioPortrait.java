package com.deutschmeister.core;

/** A small vector puppet, in a 210 x 200 viewport. All angles are in radians. */
public abstract class StudioPortrait {
    protected abstract void fill(int argb,float[] xy);
    private double cos=1,sin=0,dy=0;
    private void shape(int color,float... p){
        for(int i=0;i<p.length;i+=2){
            double x=p[i]-106,y=p[i+1]-126;
            p[i]=(float)(106+x*cos-y*sin);
            p[i+1]=(float)(126+y*cos+x*sin+dy);
        }
        fill(color|0xff000000,p);
    }
    private void oval(int c,double x,double y,double w,double h){
        float[] p=new float[64];
        for(int i=0;i<32;i++){
            p[i*2]=(float)(x+w*Math.cos(i*Math.PI/16));
            p[i*2+1]=(float)(y+h*Math.sin(i*Math.PI/16));
        }
        shape(c,p);
    }
    public void paint(double time,int state,double elapsed,boolean talking){
        boolean happy=state>=SentenceStudio.RIGHT;
        double nod=happy&&elapsed<1.2?Math.pow(Math.sin(elapsed*Math.PI/.6),2):0;
        double angle=Math.sin(time*1.6)*.024+nod*.075;
        if(state==SentenceStudio.RETRY)angle-=.11*Math.min(1,elapsed*3);
        double blink=Math.min(1,Math.abs(time%3.8-2.7)*11);
        cos=1;sin=dy=0;
        shape(0x102e35,6,202,15,168,24,158,78,135,135,135,182,154,195,166,206,202);
        shape(0x214950,6,202,16,168,24,159,68,142,40,179,34,202);
        shape(0xc27426,72,129,137,129,142,152,125,202,88,202,69,149);
        shape(0x95511f,73,137,103,148,135,136,135,154,109,159,81,151);
        shape(0xf4af4a,76,151,110,161,136,156,132,161,111,165,79,156);
        shape(0x306064,73,133,44,154,60,163,45,165,82,202,96,202);
        shape(0x255058,137,133,170,155,152,161,168,167,134,202,119,202);
        shape(0xf4cb85,147,193,166,186,174,192);
        shape(0x995137,79,100,134,104,132,136,108,149,79,134);
        cos=Math.cos(angle);sin=Math.sin(angle);dy=nod*5+Math.sin(time*2)*1.3;
        oval(0xcf8058,65,84,10,16);oval(0xc27550,150,84,10,16);
        shape(0xf2b27f,66,50,91,30,133,32,149,51,147,91,138,113,118,132,95,132,72,112,65,86);
        shape(0xd7885d,121,45,144,46,149,67,144,94,135,112,122,108,114,98,120,93,115,75);
        shape(0xffcc98,75,60,111,50,125,58,98,65,75,68);
        shape(0xfad09d,71,86,98,91,87,99,74,95);
        shape(0x3c2a28,64,84,55,59,57,38,64,30,57,23,76,23,103,9,131,12,123,17,144,19,155,33,160,52,150,82,143,69,138,50,131,42,110,51,75,53,70,69);
        shape(0x644337,60,41,82,20,115,13,91,24,77,39,112,24,138,24,105,34,76,50);
        shape(0x89604a,67,33,80,22,101,17,82,25);
        shape(0xa18670,60,54,70,60,66,82);shape(0x91786b,143,52,155,46,149,78);
        shape(0x543a32,66,85,78,103,90,110,102,105,118,105,128,110,139,100,147,85,144,111,135,125,118,138,98,138,82,128,71,113);
        shape(0x775448,68,94,82,115,103,132,116,137,96,135,77,119);
        shape(0x382928,98,106,108,103,121,105,131,112,109,109,91,113);
        shape(0xb56443,110,76,118,95,109,99,104,96,113,94);
        for(int x:new int[]{87,130}){
            oval(0x142932,x,81,19,17);
            oval(x<100?0xf9bd89:0xe9a875,x,81,16,14);
            oval(0xffe6ce,x+1,81,8,4*blink);
            oval(0x342c28,x+3,81,4,4.7*blink+.45);
            if(blink>.5)oval(0xfff1de,x+4,79,1.3,1.2);
            shape(0x362c2a,x-8,81,x-4,77,x+5,76,x+10,81,x+5,78,x-4,79);
            oval(0x392925,x,60+(state==SentenceStudio.RETRY&&x>100?-4:0),10,2.4);
        }
        shape(0x152934,103,78,115,78,115,82,103,82);
        shape(0x152934,70,77,58,72,59,76,70,81);
        shape(0x152934,147,76,156,72,156,76,147,81);
        if(happy)shape(0xffefcf,94,112,110,115,126,111,119,119,111,121,103,120);
        else if(talking)oval(0x281821,110,115,10,2+Math.abs(Math.sin(time*11))*4);
        else shape(0xf6b68e,98,113,110,115,122,112,116,117,108,118);
    }
}
