package io.github.ybshayu.ns.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Move one item by insertion, keeping packages outside the current filter in their slots. */
public final class AppOrder {
    private AppOrder(){}

    public static boolean move(List<String> order,int from,int to){
        if(from<0||to<0||from>=order.size()||to>=order.size()||from==to)return false;
        Collections.rotate(order.subList(Math.min(from,to),Math.max(from,to)+1),from<to?-1:1);
        return true;
    }

    public static boolean moveVisible(List<String> order,List<String> visible,int from,int to){
        ArrayList<String> changed=new ArrayList<String>(visible);
        if(!move(changed,from,to))return false;
        int[] slots=new int[visible.size()];
        int n=0;
        for(int i=0;i<order.size()&&n<slots.length;i++){
            if(order.get(i).equals(visible.get(n)))slots[n++]=i;
        }
        if(n!=slots.length)return false;
        for(int i=0;i<n;i++)order.set(slots[i],changed.get(i));
        return true;
    }

    /** The old slot, a gap in the direction of travel, or the last visible shortcut. */
    public static int pinSource(List<String> order,int slots,int target,String pkg,String empty,
                                java.util.Set<String> installed){
        if(slots>order.size()||target<1||target>=slots||pkg==null||empty.equals(pkg))return -1;
        int old=order.indexOf(pkg);
        if(old==0)return -1;
        if(old>0&&old<slots)return old;
        // Prefer shifting right/down. If only an earlier gap exists, keep all visible apps.
        for(int i=target;i<slots;i++)if(vacant(order.get(i),empty,installed))return i;
        for(int i=target-1;i>0;i--)if(vacant(order.get(i),empty,installed))return i;
        return slots-1;
    }
    private static boolean vacant(String id,String empty,java.util.Set<String> installed){
        return empty.equals(id)||(installed!=null&&!installed.contains(id));
    }
    public static boolean pin(List<String> order,int slots,int target,String pkg,String empty,
                              java.util.Set<String> installed){
        int source=pinSource(order,slots,target,pkg,empty,installed);
        if(source<1||pkg.equals(order.get(target)))return false;
        int old=order.indexOf(pkg);
        if(old>=slots)order.set(old,empty);
        move(order,source,target);
        order.set(target,pkg);
        return true;
    }

    public static int preview(int index,int from,int to){
        if(to<0)return index;
        if(index==from)return to;
        if(index>from&&index<=to)return index-1;
        if(index<from&&index>=to)return index+1;
        return index;
    }
}
