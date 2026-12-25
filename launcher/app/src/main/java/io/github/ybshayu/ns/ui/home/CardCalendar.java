package io.github.ybshayu.ns.ui.home;

import java.util.Calendar;

/** Local month and week grids, with Monday as the first column. */
final class CardCalendar {
    final int[] week=new int[7];
    int today,month,year,column,offset,count,rows,hour;
    private final Calendar cal=Calendar.getInstance();

    void update(long now){
        cal.setTimeInMillis(now);
        year=cal.get(Calendar.YEAR);
        month=cal.get(Calendar.MONTH)+1;
        today=cal.get(Calendar.DAY_OF_MONTH);
        hour=cal.get(Calendar.HOUR_OF_DAY);
        count=cal.getActualMaximum(Calendar.DAY_OF_MONTH);
        column=(cal.get(Calendar.DAY_OF_WEEK)+5)%7;
        offset=(column-today+36)%7;
        rows=(offset+count+6)/7;
        cal.add(Calendar.DAY_OF_MONTH,-column);
        for(int i=0;i<7;i++){
            week[i]=cal.get(Calendar.DAY_OF_MONTH);
            cal.add(Calendar.DAY_OF_MONTH,1);
        }
    }
}
