package io.github.ybshayu.ns.ui.home;

/** Three separable box passes with clamped edges and integer channel rounding.
 * Scratch storage is a single line, shared by all rows, columns and passes. */
final class BoxBlur {
    private BoxBlur() {}

    static void apply(int[] pixels, int w, int h, int radius) {
        if(w<1 || h<1 || radius<1)return;
        int[] row=new int[Math.max(w,h)];
        for(int i=0;i<3;i++){
            pass(pixels,row,w,h,1,w,radius);
            pass(pixels,row,h,w,w,1,radius);
        }
    }

    private static void pass(int[] pixels,int[] row,int n,int count,int step,int pitch,int radius){
        int width=radius*2+1;
        // For widths <= 181, 255 * width^2 < 2^23. Rounding the reciprocal
        // up cannot cross the next integer, even at a fully white edge.
        // The 23-bit product fits a signed int. Our glass uses widths 5..25.
        int scale=width<=181 ? ((1<<23)+width-1)/width : 0;
        for(int y=0;y<count;y++){
            int base=y*pitch, r=0, g=0, b=0;
            for(int i=-radius;i<=radius;i++){
                int v=pixels[base+Math.min(n-1,Math.max(0,i))*step];
                r+=(v>>16)&255; g+=(v>>8)&255; b+=v&255;
            }
            int entering=base+Math.min(n-1,radius+1)*step, leaving=base;
            for(int i=0;i<n;i++){
                row[i]=scale==0 ? 0xff000000|((r/width)<<16)|((g/width)<<8)|(b/width)
                        : 0xff000000|((r*scale>>>23)<<16)|((g*scale>>>23)<<8)|(b*scale>>>23);
                int a=pixels[entering], d=pixels[leaving];
                if(i<n-radius-2)entering+=step;
                if(i>=radius)leaving+=step;
                r+=((a>>16)&255)-((d>>16)&255);
                g+=((a>>8)&255)-((d>>8)&255);
                b+=(a&255)-(d&255);
            }
            if(step==1)System.arraycopy(row,0,pixels,base,n);
            else for(int i=0;i<n;i++)pixels[base+i*step]=row[i];
        }
    }
}
