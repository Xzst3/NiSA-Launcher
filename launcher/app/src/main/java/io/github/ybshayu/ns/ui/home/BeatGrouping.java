package io.github.ybshayu.ns.ui.home;

/** Estimate subdivisions from recent onsets. No timer-generated beats. */
final class BeatGrouping {
    private static final int[] GROUPS={2,3,4,6,8};
    private static final int HISTORY=24;
    private final float[] weights=new float[HISTORY];
    private int count,group,pending,votes,anchor;
    private long last=-1;
    private float spacing;

    void reset(){
        count=group=pending=votes=anchor=0;
        last=-1;spacing=0;
    }
    int size(){return group;}

    // Prefer a repeating accent to tempo alone. Equal taps have no unique
    // meter, so use a nominal two-second cycle until accents distinguish it.
    private int estimate(){
        int n=Math.min(count,HISTORY);
        float low=1,high=0;
        for(int i=0;i<n;i++){
            low=Math.min(low,weights[i]);high=Math.max(high,weights[i]);
        }
        int best=0;
        float score=.21f;
        if(high-low>.14f){
            for(int lag:GROUPS){
                if(n<lag*2)continue;
                float strong=0,weak=1;
                for(int k=count-lag;k<count;k++){
                    strong=Math.max(strong,weights[k%HISTORY]);weak=Math.min(weak,weights[k%HISTORY]);
                }
                if(strong-weak<.14f)continue;
                float error=0;
                int pairs=Math.min(n-lag,lag*2);
                for(int i=count-pairs;i<count;i++)
                    error+=Math.abs(weights[i%HISTORY]-weights[(i-lag)%HISTORY]);
                // Prefer the fundamental cycle to multiples of the same pattern.
                float candidate=error/((high-low)*pairs)+lag*.009f;
                if(candidate<score){score=candidate;best=lag;}
            }
        }
        if(best!=0)return best;
        if(group!=0&&spacing*group>=1450&&spacing*group<=2550)return group;
        return spacing<286?8:spacing<400?6:spacing<572?4:spacing<800?3:2;
    }

    boolean pulse(long time,float weight){
        if(last>=0&&time-last<105)return false;
        if(last>=0&&time-last>1500)reset();
        if(last>=0){
            float interval=time-last;
            spacing=spacing==0?interval:spacing+.22f*(interval-spacing);
        }
        last=time;
        int index=count++;
        weights[index%HISTORY]=weight;
        if(index==0)return true;
        int candidate=estimate();
        if(candidate!=pending){pending=candidate;votes=1;}else votes++;
        if(group==0||candidate!=group&&votes>=3){
            group=candidate;
            anchor=0;
            if(count>=2*group){
                int first=count-group,peak=first;
                for(int i=first+1;i<count;i++)
                    if(weights[i%HISTORY]>weights[peak%HISTORY])peak=i;
                anchor=peak;
            }
        }
        int step=group/(group%3==0?3:2);
        return (index-anchor)%step==0;
    }
}
