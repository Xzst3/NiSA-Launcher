package io.github.ybshayu.ns.data;

public final class UiUpdatesTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static final class Host implements UiUpdates.Queue,UiUpdates.Listener {
        Runnable next;
        int posts,delivered,calls;
        public void schedule(Runnable task,int delayMs){
            check(next==null&&delayMs==80);
            next=task;posts++;
        }
        public void cancel(Runnable task){check(task==next);next=null;}
        void flush(){Runnable task=next;next=null;task.run();}
        public void onDataChanged(int fields){delivered=fields;calls++;}
    }
    public static void main(String[] args) throws Exception {
        Host host=new Host(),other=new Host();
        final UiUpdates ui=new UiUpdates(host);
        ui.changed(UiUpdates.ALL);check(host.posts==0&&!ui.active());
        ui.attach(host);
        Thread[] writers=new Thread[4];
        for(int i=0;i<writers.length;i++){
            final int field=1<<i;
            writers[i]=new Thread(new Runnable(){public void run(){
                for(int n=0;n<1000;n++)ui.changed(field);
            }});
            writers[i].start();
        }
        for(Thread t:writers)t.join();
        check(host.posts==1);
        host.flush();
        check(host.calls==1&&host.delivered==UiUpdates.ALL);
        ui.changed(UiUpdates.MUSIC);
        ui.detach(host);
        check(!ui.active()&&host.next==null);
        ui.run();
        check(host.calls==1);
        for(int i=0;i<1000;i++)ui.changed(UiUpdates.ROAD);
        check(host.posts==2);
        ui.attach(host);ui.changed(UiUpdates.MUSIC);
        ui.attach(other);ui.detach(host);
        check(ui.active()&&host.next==null);
        ui.changed(UiUpdates.WEATHER);
        host.flush();check(other.calls==1&&other.delivered==UiUpdates.WEATHER);
        for(int second=0;second<60;second++){
            for(int i=0;i<10;i++)ui.changed(UiUpdates.ROAD);
            host.flush();
            check(other.delivered==UiUpdates.ROAD);
        }
        check(other.calls==61);
        ui.detach(other);
        System.out.println("PASS callbacks: 4000 concurrent events in one window -> 1 task, 1000 hidden -> 0");
    }
}
