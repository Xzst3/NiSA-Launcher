package io.github.ybshayu.ns.ui.home;

import java.util.Arrays;

/** Convert Android's interleaved signed FFT bytes to low-to-high frequency bars. */
final class SpectrumBands {
    static final int COUNT=32;
    private final int[] edge=new int[COUNT+1];
    final float[] levels=new float[COUNT];
    // Unsquashed magnitudes retain attack and dynamic range for the cover wave.
    final float[] magnitudes=new float[COUNT];
    private final int size;

    SpectrumBands(int size,int rateHz){
        this.size=size;
        // Index 0 contains DC and Nyquist, not an ordinary real/imaginary pair.
        int limit=Math.min(size/2,Math.max(COUNT+1,Math.round(14000f*size/rateHz)));
        for(int i=0;i<=COUNT;i++){
            double f=(Math.exp(3.2*i/COUNT)-1)/(Math.exp(3.2)-1);
            edge[i]=1+i+(int)Math.round((limit-1-COUNT)*f);
        }
    }

    boolean update(byte[] fft){
        if(fft==null||fft.length!=size||size<2*(COUNT+1)){
            Arrays.fill(levels,0);Arrays.fill(magnitudes,0);return false;
        }
        boolean signal=false;
        for(int i=0;i<COUNT;i++){
            int peak=0;
            for(int bin=edge[i];bin<edge[i+1];bin++){
                int re=fft[2*bin],im=fft[2*bin+1];
                peak=Math.max(peak,re*re+im*im);
            }
            double amplitude=peak<2?0:Math.sqrt(peak);
            magnitudes[i]=(float)(amplitude/128);
            float target=Math.min(1f,(float)(Math.log1p(amplitude)/4.2));
            if(target>0)signal=true;
            levels[i]+=(target-levels[i])*(target>levels[i]?.78f:.35f);
        }
        if(!signal)Arrays.fill(levels,0);
        return signal;
    }
}
