package io.github.ybshayu.ns.data;

/**
 * Coalesce source and broadcast bursts before they enter the UI queue.
 * Binding, unbinding and delivery run on the main thread. Producers can be
 * on any thread. Nothing queued here captures an Activity.
 */
public final class UiUpdates implements Runnable {
    public static final int ROAD=1, MUSIC=2, STATUS=4, WEATHER=8;
    public static final int ALL=ROAD|MUSIC|STATUS|WEATHER;
    public interface Listener { void onDataChanged(int fields); }
    interface Queue {
        void schedule(Runnable task,int delayMs);
        void cancel(Runnable task);
    }
    private final Queue queue;
    private Listener owner;
    private int pending;

    UiUpdates(Queue queue){this.queue=queue;}

    synchronized void attach(Listener next){
        if(next==owner)return;
        if(pending!=0)queue.cancel(this);
        pending=0;
        owner=next;
    }
    synchronized void detach(Listener previous){
        if(previous==owner)attach(null);
    }
    synchronized boolean active(){return owner!=null;}

    synchronized void changed(int fields){
        if(owner==null||fields==0)return;
        boolean first=pending==0;
        pending|=fields;
        if(first)queue.schedule(this,80);
    }

    public void run(){
        final Listener target;
        final int fields;
        synchronized(this){
            target=owner;
            fields=pending;
            pending=0;
        }
        if(target!=null&&fields!=0)target.onDataChanged(fields);
    }
}
