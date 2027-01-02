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
        WeatherChoice choice=WeatherChoice.restore(false,false);
        check(choice==WeatherChoice.CALENDAR);
        check(!choice.connected(true).showsOffer(true,true));
        check(!choice.connected(false).connected(true).showsWeather(true,true));
        check(WeatherChoice.WEATHER.network(false,false)==WeatherChoice.WEATHER);
        check(WeatherChoice.WEATHER.network(true,false)==WeatherChoice.OFFER);
        check(WeatherChoice.OFFER.network(true,true)==WeatherChoice.OFFER);
        choice=WeatherChoice.WEATHER.connected(true);
        check(choice.showsWeather(true,true) && !choice.showsWeather(false,true));
        choice=choice.connected(false);
        check(choice==WeatherChoice.OFFER && !choice.showsOffer(false,true));
        choice=choice.connected(true);
        check(!choice.showsWeather(true,true) && !choice.showsOffer(true,false));
        check(choice.showsOffer(true,true));
        check(WeatherChoice.restore(false,true).connected(true)==WeatherChoice.OFFER);
        choice=WeatherChoice.CALENDAR;
        check(!choice.connected(false).connected(true).showsOffer(true,true));
        check(WeatherChoice.WEATHER.connected(false)==WeatherChoice.OFFER);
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
