package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.*;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.ybshayu.ns.ui.Ui;
import io.github.ybshayu.ns.ui.IconView;
import io.github.ybshayu.ns.data.DataHub;

/** Display only reported temperatures; the secondary panel collapses without a forecast. */
final class ForecastView extends FrameLayout {
    boolean expanded;
    private final CockpitArt art;
    private final SharedPreferences store;
    private WeatherChoice choice;
    private final LinearLayout offer;
    private final TextView note,show;
    private final IconView close;
    private int offerInk;
    private static final String[] WEEK={"一","二","三","四","五","六","日"};
    private final String[] dates=new String[31];
    private final CardCalendar grid=new CardCalendar();
    private long minute=-1;
    private String month,weekday,shortMonth;
    private final DataHub.Weather w;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r=new RectF();
    private final Shader sun=new LinearGradient(0,0,40,65,0xffffef90,0xffff900d,Shader.TileMode.CLAMP);
    private final Shader sky=new LinearGradient(0,23,0,95,0xffffffff,0xffc7e3fa,Shader.TileMode.CLAMP);
    private final Path moon=new Path();
    private static final String[] days={"今天","明天","后天"};
    ForecastView(Context c,CockpitArt art,DataHub hub,SharedPreferences store){
        super(c);this.art=art;w=hub.weather;this.store=store;
        setWillNotDraw(false);
        choice=WeatherChoice.restore(store.getBoolean("weatherCard",false),store.getBoolean("weatherOffer",false));
        for(int i=0;i<31;i++)dates[i]=String.valueOf(i+1);
        moon.moveTo(76,0);moon.cubicTo(42,10,46,60,82,65);
        moon.cubicTo(101,66,113,54,117,43);moon.cubicTo(90,57,65,26,76,0);
        offer=Ui.row(c);offer.setGravity(Gravity.CENTER_VERTICAL);
        note=Ui.text(c,"已联网",18,art.sub,true);note.setGravity(Gravity.CENTER);
        offer.addView(note,Ui.lp(0,-1,1));
        show=Ui.text(c,"显示天气",19,art.ink,true);show.setGravity(Gravity.CENTER);
        show.setOnClickListener(new OnClickListener(){public void onClick(View v){
            if(w.online&&w.usable())selectWeather(true);
            else refresh();
        }});
        offer.addView(show,118,52);
        close=Ui.icon(c,"M6 6L18 18 M18 6L6 18",24,art.sub);
        FrameLayout dismiss=new FrameLayout(c);
        dismiss.addView(close,Ui.flGravity(24,24,Gravity.CENTER));
        dismiss.setContentDescription("关闭提示，继续用日历");
        dismiss.setBackground(HomeMenu.feedback(0,0x334d99ff,16));
        dismiss.setOnClickListener(new OnClickListener(){public void onClick(View v){selectWeather(false);}});
        offer.addView(dismiss,56,56);
        addView(offer,Ui.flpm(286,56,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL,12,0,12,14));
        refresh();
    }
    boolean weatherSelected(){return choice==WeatherChoice.WEATHER;}
    private void save(WeatherChoice value){
        if(choice==value)return;
        choice=value;
        store.edit().putBoolean("weatherCard",weatherSelected())
                .putBoolean("weatherOffer",choice==WeatherChoice.OFFER).apply();
    }
    void selectWeather(boolean selected){
        save(selected?WeatherChoice.WEATHER.network(w.networkKnown,w.online):WeatherChoice.CALENDAR);
        refresh();
    }
    void refresh(){
        save(choice.network(w.networkKnown,w.online));
        boolean available=w.usable();
        boolean prompt=choice.showsOffer(w.online,available);
        offer.setVisibility(prompt?VISIBLE:GONE);
        if(prompt&&offerInk!=art.ink){
            offerInk=art.ink;
            offer.setBackground(HomeMenu.round(art.light?0x85ffffff:0x22ffffff,19));
            note.setTextColor(art.sub);
            show.setTextColor(art.light?0xff075cc2:0xffb3deff);
            show.setBackground(HomeMenu.feedback(0,0x334d99ff,16));
            close.setColor(art.sub);
        }
        String description=!weatherSelected()?"日历，长按选择卡片":
                available?"天气，点击刷新，长按选择卡片":
                "日历，天气暂不可用，点击重试，长按选择卡片";
        if(!description.equals(getContentDescription()))setContentDescription(description);
        invalidate();
    }
    private void icon(Canvas c,float x,float y,float s,String desc){
        if(desc==null||desc.length()==0)return;
        boolean rain=desc.contains("雨"),snow=desc.contains("雪");
        boolean cloudy=rain||snow||desc.contains("阴")||desc.contains("雾");
        c.save();c.translate(x,y);c.scale(s,s);p.setColor(Color.WHITE);
        if(!cloudy){
            if(grid.hour>=6&&grid.hour<18){p.setShader(sun);c.drawCircle(desc.equals("晴")?56:79,desc.equals("晴")?48:35,35,p);}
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
        int bottom=offer.getVisibility()==VISIBLE?78:0;
        h=Math.min(h,(height-bottom)/scale);
        c.save();c.translate(0,(height-bottom-h*scale)/2);c.scale(scale,scale);
        long now=System.currentTimeMillis();
        if(minute!=now/60000L){
            minute=now/60000L;grid.update(now);
            shortMonth=grid.month+" 月";
            month=grid.year+" 年   "+shortMonth;
            weekday="星期"+WEEK[grid.column];
        }
        synchronized(w){
            if(!choice.showsWeather(w.online,w.usable())){
                calendar(c,a,h,full);
                c.restore();return;
            }
            String age=w.ageLabel();
            art.type(c,w.loading?"正在刷新…":w.city,27,40,23,art.ink,false,a-48-(age.isEmpty()?0:112));
            if(!w.loading&&!age.isEmpty())art.type(c,age,a-74,40,17,art.sub,true,106);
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
    private void calendar(Canvas c,float a,float h,boolean full){
        float k=h/(full?549:335);
        if(full){
            art.type(c,month,27,54*k,27,art.ink,false,a-143);
            art.type(c,weekday,a-68,54*k,21,art.sub,true,90);
        }else{
            art.number(c,dates[grid.today-1],a*.32f,90*k,94*k,art.ink,true);
            art.type(c,shortMonth,a*.56f,90*k-22,25,art.ink,false,a*.4f);
            art.type(c,weekday,a*.56f,90*k+22,21,art.sub,false,a*.4f);
        }
        float line=(full?103:172)*k;
        p.setColor(art.ink);p.setAlpha(45);p.setStrokeWidth(1);
        c.drawLine(26,line,a-26,line,p);
        float start=(full?146:218)*k;
        int rows=full?grid.rows:1;
        float gap=(h-start-54*k)/rows;
        float col=(a-38)/7;
        for(int i=0;i<7;i++){
            float x=19+(i+.5f)*col;
            art.type(c,WEEK[i],x,start,18,art.sub,true,col);
            for(int j=0;j<rows;j++){
                int day=full?1+i-grid.offset+7*j:grid.week[i];
                if(full&&(day<1||day>grid.count))continue;
                float y=start+gap*(j+1);
                boolean current=full?day==grid.today:i==grid.column;
                if(current){
                    p.setColor(art.light?0xff175adc:0xffd5ecff);
                    c.drawCircle(x,y,Math.min(21,col*.43f),p);
                }
                art.number(c,dates[day-1],x,y,full?22:20,!current?art.ink:art.light?Color.WHITE:0xff0c2846,true);
            }
        }
    }
    private static String range(int low,int high){
        return low==Integer.MIN_VALUE||high==Integer.MIN_VALUE?"":low+"° / "+high+"°";
    }
}
