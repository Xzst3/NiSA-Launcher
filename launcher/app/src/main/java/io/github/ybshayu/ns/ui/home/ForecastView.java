package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.Calendar;
import io.github.ybshayu.ns.data.Prefs;
import io.github.ybshayu.ns.data.DataHub;

/** Display only reported temperatures; the secondary panel collapses without a forecast. */
final class ForecastView extends View {
    boolean expanded;
    private final CockpitArt art;
    private final Prefs prefs;
    private static final String[] WEEK={"一","二","三","四","五","六","日"};
    private final String[] dates=new String[31];
    private final Calendar cal=Calendar.getInstance();
    private long minute=-1;
    private int today,offset,count,dayIndex;
    private String month,weekday;
    private final DataHub.Weather w;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r=new RectF();
    private final Shader sun=new LinearGradient(0,0,40,65,0xffffef90,0xffff900d,Shader.TileMode.CLAMP);
    private final Shader sky=new LinearGradient(0,23,0,95,0xffffffff,0xffc7e3fa,Shader.TileMode.CLAMP);
    private final Path moon=new Path();
    private static final String[] days={"今天","明天","后天"};
    ForecastView(Context c,CockpitArt art,DataHub hub){
        super(c);this.art=art;w=hub.weather;prefs=new Prefs(c);
        for(int i=0;i<31;i++)dates[i]=String.valueOf(i+1);
        moon.moveTo(76,0);moon.cubicTo(42,10,46,60,82,65);
        moon.cubicTo(101,66,113,54,117,43);moon.cubicTo(90,57,65,26,76,0);
        setContentDescription("刷新天气");
    }
    private void icon(Canvas c,float x,float y,float s,String desc){
        if(desc==null||desc.length()==0)return;
        boolean rain=desc.contains("雨"),snow=desc.contains("雪");
        boolean cloudy=rain||snow||desc.contains("阴")||desc.contains("雾");
        c.save();c.translate(x,y);c.scale(s,s);p.setColor(Color.WHITE);
        if(!cloudy){
            if(art.light){p.setShader(sun);c.drawCircle(desc.equals("晴")?56:79,desc.equals("晴")?48:35,35,p);}
            else{p.setColor(0xffffebaf);c.drawPath(moon,p);}
        }
        if(!desc.equals("晴")){
            if(rain||snow)c.translate(0,-10);
            p.setColor(Color.WHITE);p.setShader(sky);
            c.drawCircle(24,71,22,p);c.drawCircle(48,56,29,p);c.drawCircle(81,69,24,p);
            r.set(23,62,83,93);c.drawRect(r,p);p.setShader(null);
            if(rain||snow){
                p.setColor(snow?Color.WHITE:0xff5fb8ff);p.setStrokeWidth(5);p.setStrokeCap(Paint.Cap.ROUND);
                for(int i=0;i<3;i++)c.drawLine(32+i*21,102,32+i*21-(snow?0:5),snow?103:112,p);
            }
        }
        p.setShader(null);c.restore();
    }
    protected void onDraw(Canvas c){
        int width=getWidth(),height=getHeight();
        boolean full=expanded;
        float h=full?549:335;
        float scale=Math.min(height/h,width/(full?409f:361f));
        float a=width/scale;
        c.save();c.translate(0,(height-h*scale)/2);c.scale(scale,scale);
        synchronized(w){
            if(!w.usable()){
                calendar(c,a,h,full);
                c.restore();return;
            }
            art.type(c,w.city,27,40,23,art.ink,false,a-48);
            String temp=w.temp+"°";
            float size=full?96:78;
            art.text.setTypeface(art.bold);art.text.setTextSize(size);
            size=Math.min(size,size*(a*.53f-24)/Math.max(1,art.text.measureText(temp)));
            art.number(c,temp,26,full?147:128,size,art.ink,false);
            icon(c,a-(full?173:142),full?85:79,full?1.25f:1f,w.text);
            String range=range(w.tempMin,w.tempMax);
            art.type(c,w.text+"   "+range,27,full?235:219,full?24:21,art.ink,false,a-54);
            String wind=(w.windDir+" "+w.windPower+(w.windPower.isEmpty()||w.windPower.endsWith("级")?"":" 级")).trim();
            if(!wind.isEmpty()){
                float y=full?278:256;p.setColor(art.ink);p.setAlpha(48);p.setStrokeWidth(1);
                c.drawLine(27,y,a-27,y,p);art.type(c,wind,27,y+35,21,art.ink,false,a-54);
            }
            if(full){
                r.set(24,354,a-24,522);p.setColor(art.light?0x5cffffff:0x20ffffff);c.drawRoundRect(r,21,21,p);
                if(!w.forecasts[1].isEmpty()&&!w.forecasts[2].isEmpty()){
                    for(int i=0;i<3;i++){
                        float x=24+(a-48)*(i+.5f)/3;
                        art.type(c,days[i],x,380,19,art.ink,true,112);
                        String desc=i==0?w.text:w.conditions[i];
                        if(!desc.isEmpty())icon(c,x-30,411,.56f,desc);
                        else art.type(c,"气温",x,435,18,art.sub,true,106);
                        art.type(c,i==0?range:w.forecasts[i],x,493,17,art.ink,true,116);
                    }
                }else{
                    art.type(c,"气象更新",a/2,410,20,art.sub,true,a-65);
                    art.type(c,w.reportTime.isEmpty()?"今天":w.reportTime,a/2,461,23,art.ink,true,a-65);
                }
            }
        }
        c.restore();
    }
    // Use the local calendar if the unit is offline. No placeholder forecasts.
    private void calendar(Canvas c,float a,float h,boolean full){
        long now=System.currentTimeMillis();
        if(minute!=now/60000L){
            minute=now/60000L;cal.setTimeInMillis(now);
            today=cal.get(Calendar.DAY_OF_MONTH);
            month=cal.get(Calendar.YEAR)+" 年   "+(cal.get(Calendar.MONTH)+1)+" 月";
            dayIndex=(cal.get(Calendar.DAY_OF_WEEK)+5)%7;
            offset=(dayIndex-today+36)%7;
            weekday="星期"+WEEK[dayIndex];
            count=cal.getActualMaximum(Calendar.DAY_OF_MONTH);
        }
        float top=full?64:58;
        art.type(c,month,28,top,full?25:22,art.ink,false,a-155);
        art.type(c,weekday,a-105,top,full?21:20,art.sub,false,92);
        float start=full?126:118;
        int rows=full?(count+offset+6)/7:1;
        float gap=full?Math.min(53,273f/rows):56;
        float col=(a-44)/7;
        for(int i=0;i<7;i++){
            float x=22+(i+.5f)*col;
            art.type(c,WEEK[i],x,start,17,art.sub,true,col);
            for(int j=0;j<rows;j++){
                int day=full?1+i-offset+7*j:today+i-dayIndex;
                if(day<1||day>count)continue;
                float y=start+gap*(j+1);
                if(day==today){
                    p.setColor(art.light?0xff175adc:0xffd5ecff);
                    c.drawCircle(x,y,Math.min(20,col*.43f),p);
                }
                art.number(c,dates[day-1],x,y,19,day!=today?art.ink:art.light?Color.WHITE:0xff0c2846,true);
            }
        }
        float y=h-62;
        r.set(25,y-31,a-25,y+31);
        p.setColor(art.light?0x65ffffff:0x21ffffff);
        c.drawRoundRect(r,17,17,p);
        String city=prefs.getWeatherManualName();
        String label=w.loading?"正在更新天气":(city==null||city.isEmpty()?"选择天气城市":city+" · 天气设置");
        art.type(c,label,a/2,y,20,art.ink,true,a-73);
    }
    private static String range(int low,int high){
        return low==Integer.MIN_VALUE||high==Integer.MIN_VALUE?"":low+"° / "+high+"°";
    }
}
