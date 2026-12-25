package io.github.ybshayu.ns.ui.home;

/** Only a deliberate choice can leave the calendar for weather. */
enum WeatherChoice {
    CALENDAR, WEATHER, OFFER;

    static WeatherChoice restore(boolean selected,boolean pending){
        return pending?OFFER:selected?WEATHER:CALENDAR;
    }
    WeatherChoice connected(boolean online){
        return this==WEATHER&&!online?OFFER:this;
    }
    boolean showsWeather(boolean online,boolean usable){
        return this==WEATHER&&online&&usable;
    }
    boolean showsOffer(boolean online,boolean usable){
        return this==OFFER&&online&&usable;
    }
}
