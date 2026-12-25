package io.github.ybshayu.ns.ui.home;

public final class SpectrumBandsTest {
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }
    private static int peak(SpectrumBands data){
        int result=0;
        for(int i=0;i<data.levels.length;i++){
            check(data.levels[i]>=0&&data.levels[i]<=1,"Level outside bounds");
            if(data.levels[i]>data.levels[result])result=i;
        }
        return result;
    }
    public static void main(String[] args){
        for(int n:new int[]{128,256,512,1024}){
            for(int rate:new int[]{8000,44100,48000}){
                SpectrumBands low=new SpectrumBands(n,rate),high=new SpectrumBands(n,rate);
                byte[] bytes=new byte[n];
                check(!low.update(bytes),"Silent FFT must be hidden");
                bytes[0]=100;bytes[1]=-128;
                check(!low.update(bytes),"DC and Nyquist must be ignored");
                bytes[2]=-100;
                check(low.update(bytes),"Signed real sample");
                check(Math.abs(low.magnitudes[0]-100f/128)<.0001f,"Linear FFT magnitude");
                bytes[2]=-125;
                low.update(bytes);
                check(low.magnitudes[0]>0.95f,"Loud attacks must stay distinct");
                bytes[2]=0;bytes[2*(n/5)+1]=-128;
                check(high.update(bytes),"Imaginary component");
                check(peak(high)>peak(low),"Frequencies out of order");
                check(!low.update(new byte[n]),"Must clear on silence");
                for(float value:low.magnitudes)check(value==0,"Stale attack");
                for(float value:low.levels)check(value==0,"Stale signal");
                check(!high.update(null)&&!high.update(new byte[4]),"No input must hide bars");
            }
        }
        System.out.println("PASS FFT silence, signed magnitudes, ordering, missing data and 12 size/rate pairs");
    }
}
