package com.tmwrath.evokb.keyboard;

import java.util.Arrays;

/** Reusable, density-independent heat field. Touch samples deposit fuel, not particles per event. */
final class FireField {
    private final int w,h;
    private final float[] fuel, noise = new float[256*256];
    private float[] heat, next;
    private final int[] pixels, ramp = new int[512];
    private final float[] sparkX=new float[42], sparkY=new float[42], sparkLife=new float[42], sparkDrift=new float[42];
    private int sparkHead;
    private long last=-1000, tick;
    private int phase, seed=7619;
    private static final int LIFE=512;

    FireField(int width,int height) {
        w=width; h=height;
        fuel=new float[w*h]; heat=new float[w*h]; next=new float[w*h]; pixels=new int[w*h];
        for(int i=0;i<noise.length;i++) noise[i]=random();
        for(int i=0;i<ramp.length;i++) {
            float t=i/320f;
            int a=channel(t*1.8f-.06f), r=channel(.81f+t), g=channel(1.24f*t-.13f), b=channel(1.75f*t-1.11f);
            ramp[i]=a==0 ? 0 : (a<<24)|(r<<16)|(g<<8)|b;
        }
    }
    private static int channel(float v) { return Math.min(255,Math.max(0,(int)(v*255))); }
    private float random() {
        seed^=seed<<13; seed^=seed>>>17; seed^=seed<<5;
        return (seed>>>8)*(1f/16777216);
    }
    boolean alive(long now) { return now-last<LIFE; }
    void clear() {
        Arrays.fill(sparkLife,0); Arrays.fill(heat,0); Arrays.fill(fuel,0); Arrays.fill(pixels,0); last=-1000;
    }
    void stroke(float x,float y,float endX,float endY,float radius,long now) {
        advance(now);
        last=now;
        float dx=endX-x,dy=endY-y;
        int n=Math.min(w+h,1+(int)Math.max(Math.abs(dx),Math.abs(dy)));
        float r=radius*1.65f, inv=1/(r*r);
        for(int j=0;j<=n;j++) {
            float cx=x+dx*j/n,cy=y+dy*j/n;
            if (random()<.047f) {
                int s=sparkHead; sparkHead=(sparkHead+1)%sparkLife.length;
                sparkX[s]=cx; sparkY[s]=cy; sparkLife[s]=.6f+.4f*random(); sparkDrift[s]=random()-.5f;
            }
            for(int v=Math.max(0,(int)(cy-r));v<=cy+r && v<h;v++) {
                for(int u=Math.max(0,(int)(cx-r));u<=cx+r && u<w;u++) {
                    float a=u-cx,b=v-cy, f=1-(a*a+b*b)*inv;
                    if(f<=0) continue;
                    int k=v*w+u;
                    fuel[k]=Math.max(fuel[k],f*f);
                    heat[k]=Math.max(heat[k],1.25f*f*f);
                }
            }
        }
    }
    private void advance(long now) {
        if(!alive(now)) {
            if(last>=0) clear();
            tick=now;
            return;
        }
        // Bound catch-up after UI stalls. A long pause must never queue dozens of simulation frames.
        tick=Math.max(tick,now-80);
        while(tick+16<=now) { tick+=16; step(); }
    }
    private static float mix(float a,float b,float t) { return a+(b-a)*t; }
    private float turbulence(int x,int y) {
        int a=((y>>3)&255)*256,b=(a+256)&65535,c=(x>>3)&255,d=(c+1)&255;
        float u=(x&7)*.125f;
        return mix(mix(noise[a+c],noise[a+d],u),mix(noise[b+c],noise[b+d],u),(y&7)*.125f);
    }
    private void step() {
        for(int i=0;i<sparkLife.length;i++) if(sparkLife[i]>0) {
            sparkLife[i]-=.041f;
            sparkY[i]-=1.75f+sparkLife[i]*1.35f;
            sparkX[i]+=sparkDrift[i]+.75f*(turbulence((int)sparkX[i],phase)-.5f);
        }
        phase=(phase+1)&2047;
        // Transport heat upward in a rolling flow. A finer, faster layer shreds the edges.
        for(int y=0,k=0;y<h;y++) for(int x=0;x<w;x++,k++) {
            float f=fuel[k]=Math.max(0,fuel[k]-.089f);
            int below=k+2*w;
            if(f==0 && heat[k]==0 && below+2<heat.length && heat[below]==0 && heat[below-2]==0 && heat[below+2]==0) {
                next[k]=0; continue;
            }
            float roll=turbulence(x+phase,y+2*phase)-.5f;
            float fine=turbulence(3*x-phase,2*y+5*phase)-.5f;
            float sx=x+roll*3.4f+fine*1.6f;
            float sy=y+1.9f+2.5f*(turbulence(x+73,y+phase)-.5f)+fine;
            float t=0;
            if(sx>=0 && sx<w-1 && sy<h-1) {
                int ix=(int)sx,iy=(int)sy,i=iy*w+ix;
                t=mix(mix(heat[i],heat[i+1],sx-ix),mix(heat[i+w],heat[i+w+1],sx-ix),sy-iy);
            }
            float rising=t*(.945f+.19f*fine)-.017f;
            next[k]=Math.max(0,Math.max(rising,f*(1.18f+.68f*roll+.32f*random())));
        }
        float[] tmp=heat; heat=next; next=tmp;
    }
    int[] frame(long now) {
        advance(now);
        for(int i=0;i<pixels.length;i++) pixels[i]=ramp[Math.min(511,(int)(heat[i]*320))];
        for(int i=0;i<sparkLife.length;i++) if(sparkLife[i]>0) {
            int x=(int)sparkX[i], y=(int)sparkY[i];
            if(x>=0 && x<w && y>=0 && y<h-1 && heat[y*w+x]<.2f) {
                pixels[y*w+x]=ramp[(int)(sparkLife[i]*335)];
                pixels[(y+1)*w+x]=ramp[(int)(sparkLife[i]*162)];
            }
        }
        return pixels;
    }
}
