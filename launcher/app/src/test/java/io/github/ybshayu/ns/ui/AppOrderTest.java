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
