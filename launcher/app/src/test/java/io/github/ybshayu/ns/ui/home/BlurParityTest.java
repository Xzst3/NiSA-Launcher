package io.github.ybshayu.ns.ui.home;

import java.util.Arrays;
import java.util.Random;

/** Compare with a direct, clamped neighborhood sum independent of the sliding window. */
public final class BlurParityTest {
    private static int[] reference(int[] src,int w,int h,int radius){
        int[] a=src.clone(), b=new int[a.length];
        for(int pass=0;pass<6;pass++){
            boolean horizontal=pass%2==0;
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                int red=0,green=0,blue=0;
                for(int j=-radius;j<=radius;j++){
                    int sx=horizontal?Math.min(w-1,Math.max(0,x+j)):x;
                    int sy=horizontal?y:Math.min(h-1,Math.max(0,y+j));
                    int color=a[sy*w+sx];
                    red+=(color>>>16)&255;
                    green+=(color>>>8)&255;
                    blue+=color&255;
                }
                int d=radius*2+1;
                b[y*w+x]=0xff000000|((red/d)<<16)|((green/d)<<8)|(blue/d);
            }
            int[] tmp=a; a=b; b=tmp;
        }
        return a;
    }

    public static void main(String[] args){
        Random r=new Random(76319);
        int count=0;
        for(int radius:new int[]{1,2,5,6,9,12,90,91}){
            int[] edges={0,0xffffff,0xff0000,0xffff,0x7f8081,0xffffff};
            int[] pixels=edges.clone();
            BoxBlur.apply(pixels,3,2,radius);
            if(!Arrays.equals(pixels,reference(edges,3,2,radius)))
                throw new AssertionError("edge replication at "+radius);
        }
        for(int[] wh:new int[][]{{1,1},{3,2},{1,35},{27,1},{84,48},{320,180},{320,192},{320,120}}){
            int w=wh[0], h=wh[1];
            int[] image=new int[w*h];
            for(int i=0;i<image.length;i++)image[i]=r.nextInt();
            for(int radius:new int[]{2,5,6,9,12}){
                int[] pixels=image.clone();
                BoxBlur.apply(pixels,w,h,radius);
                if(!Arrays.equals(pixels,reference(image,w,h,radius)))
                    throw new AssertionError(w+"x"+h+" radius="+radius);
                count+=pixels.length;
            }
        }
        System.out.println("BoxBlur: "+count+" pixels matched");
    }
}
