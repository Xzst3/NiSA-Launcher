package io.github.ybshayu.ns.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class AppOrderTest {
    static void check(boolean condition){if(!condition)throw new AssertionError();}
    public static void main(String[] args){
        List<String> all=Arrays.asList("a","hidden","b","other","c","d");
        check(AppOrder.moveVisible(all,Arrays.asList("a","b","c","d"),0,2));
        check(all.equals(Arrays.asList("b","hidden","c","other","a","d")));
        check(!AppOrder.moveVisible(all,Arrays.asList("missing","b"),1,0));
        check(!AppOrder.move(all,1,-1));
        check(!AppOrder.move(all,1,all.size()));
        List<String> pins=Arrays.asList("@apps","a","-","b","-","c");
        check(AppOrder.move(pins,3,1));
        check(pins.equals(Arrays.asList("@apps","b","a","-","-","c")));
        for(int slots=5;slots<=6;slots++){
            for(int position=1;position<slots;position++){
                List<String> full=Arrays.asList("@apps","a","b","c","d","e");
                List<String> expected=new ArrayList<String>(full);
                expected.add(position,"x");expected.remove(slots);
                check(AppOrder.pinSource(full,slots,position,"x","-",null)==slots-1);
                check(AppOrder.pin(full,slots,position,"x","-",null));
                check(full.equals(expected));
                check(!AppOrder.pin(full,slots,position,"x","-",null));
                for(int gap=1;gap<slots;gap++){
                    List<String> partial=Arrays.asList("@apps","a","b","c","d","e");
                    partial.set(gap,"-");
                    expected=new ArrayList<String>(partial);
                    expected.remove(gap);expected.add(position,"x");
                    check(AppOrder.pin(partial,slots,position,"x","-",null));
                    check(partial.equals(expected));
                }
            }
        }
        List<String> dock=Arrays.asList("@apps","a","b","c","d","e");
        check(!AppOrder.pin(dock,5,0,"x","-",null));
        check(!AppOrder.pin(dock,5,5,"x","-",null));
        check(AppOrder.pin(dock,5,2,"x","-",null));
        check(dock.equals(Arrays.asList("@apps","a","x","b","c","e")));
        check(AppOrder.pin(dock,5,4,"x","-",null));
        check(dock.equals(Arrays.asList("@apps","a","b","c","x","e")));
        check(AppOrder.pin(dock,5,1,"e","-",null));
        check(dock.equals(Arrays.asList("@apps","e","a","b","c","-")));
        dock=Arrays.asList("@apps","-","b","c","-","e");
        check(AppOrder.pin(dock,6,2,"n","-",null));
        check(dock.equals(Arrays.asList("@apps","-","n","b","c","e")));
        dock=Arrays.asList("@apps","a","b","gone","d","e");
        check(AppOrder.pin(dock,6,1,"x","-",new java.util.HashSet<String>(Arrays.asList("a","b","d","e","x"))));
        check(dock.equals(Arrays.asList("@apps","x","a","b","d","e")));
        for(int size=2;size<=48;size++){
            for(int i=0;i<size;i++)for(int j=0;j<size;j++){
                ArrayList<String> order=new ArrayList<String>();
                for(int k=0;k<size;k++)order.add(Integer.toString(k));
                check(AppOrder.move(order,i,j)==(i!=j));
                for(int k=0;k<size;k++)check(order.get(AppOrder.preview(k,i,j)).equals(Integer.toString(k)));
            }
        }
    }
}
