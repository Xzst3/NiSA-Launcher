package io.github.ybshayu.ns.ui.home;

import java.util.GregorianCalendar;
import java.util.Arrays;

public final class CardCalendarTest {
    private static void check(boolean valid){
        if(!valid)throw new AssertionError();
    }
    private static CardCalendar grid(int year,int month,int day){
        CardCalendar result=new CardCalendar();
        result.update(new GregorianCalendar(year,month-1,day,12,0).getTimeInMillis());
        return result;
    }
    public static void main(String[] args){
        for(int bits=0;bits<8;bits++){
            check(CardCalendar.showWeather((bits&4)!=0,(bits&2)!=0,(bits&1)!=0)==(bits==7));
        }
        CardCalendar leap=grid(2024,2,29);
        check(leap.count==29 && leap.column==3 && leap.offset==3);
        check(Arrays.equals(leap.week,new int[]{26,27,28,29,1,2,3}));
        CardCalendar jan=grid(2027,1,1);
        check(Arrays.equals(jan.week,new int[]{28,29,30,31,1,2,3}));
        check(grid(2021,2,20).rows==4);
        check(grid(2026,3,31).rows==6);
        for(int year=2024;year<=2032;year++){
            for(int month=1;month<=12;month++){
                CardCalendar first=grid(year,month,1);
                CardCalendar last=grid(year,month,first.count);
                check(first.offset==first.column && first.offset==last.offset);
                check(last.rows==first.rows && first.rows>=4 && first.rows<=6);
                check(last.week[last.column]==first.count);
            }
        }
    }
}
