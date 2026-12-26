package cn.hoax.tv;

/** Star motion and bounds using synthetic FFT magnitudes only. */
public final class StarFieldTest {
    private static int cases;
    private static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
        cases++;
    }
    public static void main(String[] args){
        StarField field=new StarField();
        float[] fft=new float[32];fft[0]=1;
        field.step(fft,500);
        float y=field.y[0];
        check(field.brightness[0]>0&&field.brightness[1]==0,"FFT band response");
        field.step(fft,500);check(field.y[0]==y,"no duplicate animation");
        field.step(fft,55000);
        check(Math.abs(y-field.y[0])<.04f,"resume has no burst");
        for(int t=0;t<440;t++){
            field.step(fft,55100+t*66);
            for(int j=0;j<StarField.COUNT;j++)
                if(!(field.y[j]>=0&&field.y[j]<=1&&field.x[j]>=-.02f&&field.x[j]<1.02f))
                    throw new AssertionError("particle bounds");
        }
        System.out.println("Star field OK: "+cases+" checks plus particle simulation");
    }
}
