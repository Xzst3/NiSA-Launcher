package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import java.text.NumberFormat;
import java.util.Locale;
import io.github.ybshayu.ns.data.DataHub;

/** One canvas and one car texture for both layouts. Only this layer animates. */
final class DriveView extends View {
    private final CockpitArt art;
    private final DataHub hub;
    private Bitmap vehicle;
    private android.os.AsyncTask<Void,Void,Bitmap> loading;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final float[] edges=new float[8];
    private final Path[] lamps={new Path(),new Path()};
    private final RectF brakeBar=new RectF();
    private final Shader[] halos=new Shader[2];
    private final RectF car=new RectF(),ground=new RectF();
    private final Matrix transform=new Matrix();
    private final NumberFormat commas=NumberFormat.getIntegerInstance(Locale.US);
    private Shader road,white,blue,red,forwardFlash,brakeFlash,shadow;
    private final RoadMotion cue=new RoadMotion();
    private float top,center;
    private int brake=-1;
    private long pressedAt=-1;
    private int speed=-2,fuel=-1;
    private long mileage=-1;
    private String digits="",oil="",odo="",outside="";
    private boolean wide,showData,active;
    private boolean lightRoad;
    private float target,digitHalf,unitWidth;
    private int measuredSpeed=-1;
    private boolean measuredWide;
    private boolean framePending;
    private final Runnable step=new Runnable(){
        public void run(){framePending=false;if(active&&isShown())invalidate();}
    };

    DriveView(Context c,CockpitArt art,DataHub hub){
        super(c);this.art=art;this.hub=hub;
        setContentDescription("车速与车辆数据");
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
    }
    void configure(boolean panoramic,boolean data){
        wide=panoramic;showData=data;
        if(road==null||art.light!=lightRoad)setup();
        invalidate();
    }
    void running(boolean run){
        if(active==run)return;
        active=run;cue.reset();
        removeCallbacks(step);framePending=false;
        if(run){loadVehicle();invalidate();}
    }
    // Both dashboards use the same square artwork. The sprite never exceeds 46%
    // of the physical screen height, even on the wider layout.
    private void loadVehicle(){
        if(loading!=null||vehicle!=null)return;
        final Context app=getContext().getApplicationContext();
        final int h=app.getResources().getDisplayMetrics().heightPixels;
        final int sample=h>0&&h<=640?4:h<=1280?2:1;
        loading=new android.os.AsyncTask<Void,Void,Bitmap>(){
            protected Bitmap doInBackground(Void... unused){
                Bitmap image=CockpitArt.load(app,"encore.png",sample);
                return image!=null||isCancelled()?image:CockpitArt.load(app,"encore.png",sample*2);
            }
            protected void onPostExecute(Bitmap image){
                if(loading!=this)return;
                loading=null;
                vehicle=image;
                if(active)invalidate();
            }
        };
        loading.execute();
    }
    void releaseIfIdle(){
        if(active)return;
        if(loading!=null){loading.cancel(false);loading=null;}
        vehicle=null;
    }
    @Override protected void onDetachedFromWindow(){
        active=false;
        releaseIfIdle();
        removeCallbacks(step);
        framePending=false;
        cue.reset();
        super.onDetachedFromWindow();
    }
    void refresh(){
        if(!active)return;
        long time=SystemClock.elapsedRealtime();
        int v=Math.round(hub.motion.speedKmh(time));float a=hub.motion.intensity(time);
        int f=hub.fuelPercent();long m=hub.totalMileage();
        // A frame can expire the speed between two GPS updates. Compare against
        // what was actually drawn so an identical speed can replace the dashes.
        String temp=hub.outsideTemperature();
        if(f==fuel&&m==mileage&&v==speed&&a==target&&brake==hub.brakeLevel()
                &&pressedAt==hub.brakePressedAt()&&outside.equals(temp))return;
        outside=temp;
        if(f!=fuel||m!=mileage){
            fuel=f;mileage=m;
            oil=f>=0&&f<=100?f+"%":"";
            odo=m>0&&m<10000000?commas.format(m):"";
        }
        invalidate();
    }
    protected void onSizeChanged(int w,int h,int ow,int oh){setup();}
    private Shader vertical(int a,int b,int d,int end){
        return new LinearGradient(0,top,0,getHeight(),new int[]{a,b,d,end},
                new float[]{0,.43f,.80f,1},Shader.TileMode.CLAMP);
    }
    private void setup(){
        float w=getWidth(),h=getHeight();
        if(w<=0||h<=0)return;
        center=w*.5f;top=.218f*h;
        boolean day=lightRoad=art.light;
        road=vertical(0,day?0x224d668f:0x30041127,day?0x374d668f:0x5c041127,0);
        white=vertical(0,day?0xa0ffffff:0x55d9e7ff,day?0xeeffffff:0x96d9e7ff,0);
        blue=vertical(0,day?0x990065f7:0x803cbfff,day?0xff0067f8:0xff3cbfff,0);
        red=vertical(0,0x82f13245,day?0xffdb1628:0xffff3946,0);
        // Two slim tinted sweeps, aligned with the existing perspective lines.
        float span=(h-top)*.38f;
        forwardFlash=new LinearGradient(0,-span,0,span*.22f,
                new int[]{0x000793ff,0xf013afff,0xffd5faff,0x000793ff},
                new float[]{0,.64f,.82f,1},Shader.TileMode.CLAMP);
        brakeFlash=new LinearGradient(0,-span*.22f,0,span,
                new int[]{0x00ff1912,0xffffc0ac,0xffff2a19,0x00ff1912},
                new float[]{0,.18f,.40f,1},Shader.TileMode.CLAMP);
        for(int j=0;j<2;j++){
            float sign=j*2-1;
            int i=j*4;
            edges[i]=center+sign*.100f*w;edges[i+1]=top;
            edges[i+2]=center+sign*.458f*w;edges[i+3]=h;
        }
        lane.reset();lane.moveTo(center-.104f*w,top);lane.lineTo(center+.104f*w,top);
        lane.lineTo(center+.48f*w,h);lane.lineTo(center-.48f*w,h);lane.close();
        float size=Math.min(w,h)*.46f,bottom=h*.786f;
        float height=size;
        car.set(center-size*.5f,bottom-height,center+size*.5f,bottom);
        ground.set(center-.60f*size,bottom-.18f*size,center+.60f*size,bottom+.075f*size);
        shadow=new RadialGradient(0,0,1,0xcb00091c,0x0000091c,Shader.TileMode.CLAMP);
        // Keep the paths in view coordinates. Subpixel paths scaled up by the old
        // hardware renderer can produce a stray stroke across the entire car.
        brakeBar.set(car.left+.414f*size,car.top+.2325f*height,
                car.left+.586f*size,car.top+.2475f*height);
        for(int i=0;i<2;i++){
            float x=i==0?car.left:car.right,dx=i==0?size:-size;
            Path lamp=lamps[i];lamp.rewind();
            lamp.moveTo(x+.059f*dx,car.top+.415f*height);
            lamp.lineTo(x+.079f*dx,car.top+.454f*height);
            lamp.lineTo(x+.092f*dx,car.top+.462f*height);
            lamp.lineTo(x+.145f*dx,car.top+.476f*height);
            lamp.lineTo(x+.245f*dx,car.top+.485f*height);
            halos[i]=new RadialGradient(0,0,1,0xdfff2415,0x00ff1b08,Shader.TileMode.CLAMP);
            transform.setScale(.17f*size,.12f*height);
            transform.postTranslate(x+.10f*dx,car.top+.46f*height);
            halos[i].setLocalMatrix(transform);
        }
    }
    private final Path lane=new Path();
    private void edge(Canvas c,Shader shader,float width,int opacity){
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);p.setShader(shader);
        p.setAlpha(Math.min(255,opacity));
        // Batch the two straight edges. The old GPU path cache otherwise
        // rasterizes a large mostly transparent mask for each diagonal.
        c.drawLines(edges,p);
    }
    protected void onDraw(Canvas c){
        if(road==null)return;
        long t=SystemClock.elapsedRealtime();
        int v=Math.round(hub.motion.speedKmh(t));
        if(v!=speed){speed=v;digits=v<0?"–":String.valueOf(v);}
        target=hub.motion.intensity(t);
        brake=hub.brakeLevel();
        pressedAt=hub.brakePressedAt();
        cue.step(t,v,target,brake,pressedAt);
        p.setStyle(Paint.Style.FILL);p.setShader(road);p.setAlpha(255);
        c.drawPath(lane,p);
        float stroke=wide?4.4f:3.8f;
        float forward=cue.blue*(1-cue.red);
        edge(c,white,stroke,(int)(218-94*Math.max(forward,cue.red)));
        if(forward>0)trail(c,blue,forwardFlash,stroke,forward);
        if(cue.red>0)trail(c,red,brakeFlash,stroke,cue.red);
        p.setShader(null);p.setColor(Color.WHITE);p.setStyle(Paint.Style.FILL);
        c.save();c.translate(center,ground.centerY());c.scale(ground.width()/2,ground.height()/2);
        p.setShader(shadow);c.drawCircle(0,0,1,p);c.restore();
        p.setShader(null);
        if(vehicle!=null){
            c.drawBitmap(vehicle,null,car,p);
            if(cue.red>0)braking(c,cue.red);
        }
        drawSpeed(c);
        if(wide&&showData&&(!oil.isEmpty()||!odo.isEmpty()))metrics(c);
        else if(!outside.isEmpty()&&(!wide||showData)){
            float y=getHeight()*.902f;
            art.type(c,"车外",center-42,y,20,art.sub,true,48);
            art.type(c,outside,center+32,y,26,art.ink,true,92);
        }
        if(active&&cue.animating(v,brake)&&!framePending&&getWindowVisibility()==VISIBLE&&isShown()){
            framePending=true;postDelayed(step,40);
        }
    }
    private void trail(Canvas c,Shader line,Shader marker,float width,float strength){
        edge(c,line,width*2.15f,(int)(50*strength));
        edge(c,line,width,(int)(255*strength));
        if(speed<=0)return;
        float pos=cue.phase;
        float fade=Math.min(1,Math.min(pos,1-pos)*7);
        transform.setTranslate(0,top+(.10f+.84f*pos)*(getHeight()-top));
        marker.setLocalMatrix(transform);
        edge(c,marker,width*1.35f,(int)(255*Math.min(1,strength*1.95f)*fade));
    }
    private void braking(Canvas c,float k){
        float w=car.width();
        int alpha=(int)(Math.min(1f,k)*245);
        c.save();
        c.clipRect(car.left-.08f*w,brakeBar.top-1,car.right+.08f*w,car.top+.6f*car.height());
        p.setStrokeCap(Paint.Cap.ROUND);
        for(int i=0;i<2;i++){
            p.setStyle(Paint.Style.FILL);p.setShader(halos[i]);p.setAlpha(alpha);
            float x=car.left+(i==0?.10f:.90f)*w;
            c.drawRect(x-.17f*w,car.top+.34f*car.height(),x+.17f*w,car.top+.58f*car.height(),p);
            p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setColor(0xffff1a0d);
            p.setAlpha(alpha);p.setStrokeWidth(.022f*w);c.drawPath(lamps[i],p);
            p.setColor(0xffffdda6);p.setAlpha(alpha);p.setStrokeWidth(.008f*w);c.drawPath(lamps[i],p);
        }
        p.setStyle(Paint.Style.FILL);p.setColor(0xffff250d);p.setAlpha(alpha);
        float r=brakeBar.height()*.5f;
        c.drawRoundRect(brakeBar,r,r,p);
        p.setColor(Color.WHITE);c.restore();
    }
    private void drawSpeed(Canvas c){
        float s=wide?146:110, unit=wide?25:21, y=wide?153:130;
        Paint t=art.text;t.setTypeface(art.bold);t.setColor(art.ink);t.setTextSize(s);
        if(speed<0){
            float cy=getHeight()*.155f, gap=wide?11:9, len=wide?40:31;
            p.setColor(art.ink);p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(wide?12:10);p.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(center-gap-len,cy,center-gap,cy,p);
            c.drawLine(center+gap,cy,center+gap+len,cy,p);
            p.setStrokeCap(Paint.Cap.BUTT);p.setStyle(Paint.Style.FILL);
            art.number(c,"km/h",center,cy+(wide?40:34),unit,art.sub,true);
            return;
        }
        t.setTextAlign(Paint.Align.CENTER);
        if(measuredSpeed!=speed||wide!=measuredWide){
            digitHalf=t.measureText(digits)*.5f;
            if(unitWidth==0||wide!=measuredWide){
                t.setTextSize(unit);unitWidth=t.measureText("km/h");t.setTextSize(s);
            }
            measuredSpeed=speed;measuredWide=wide;
        }
        float x=Math.min(center,getWidth()-digitHalf-unitWidth-26);
        c.drawText(digits,x,y,t);
        t.setTextSize(unit);t.setTextAlign(Paint.Align.LEFT);t.setColor(art.sub);
        c.drawText("km/h",x+digitHalf+12,y-3,t);
    }
    private void metrics(Canvas c){
        if(oil.isEmpty()&&odo.isEmpty())return;
        Paint t=art.text;t.setTextSize(32);t.setTypeface(art.bold);
        float a=oil.isEmpty()?0:90+t.measureText(oil);
        float b=odo.isEmpty()?0:122+t.measureText(odo);
        float x=center-(a+b+(a*b>0?60:0))*.5f,y=getHeight()-55;
        if(a>0){
            art.type(c,"剩余油量",x,y,19,art.sub,false,85);
            art.number(c,oil,x+90,y,32,art.ink,false);
            x+=a+30;
        }
        if(a*b>0){
            p.setColor(art.sub);p.setAlpha(92);p.setStrokeWidth(1);
            c.drawLine(x,y-12,x,y+12,p);x+=30;
        }
        if(b>0){
            art.type(c,"总里程",x,y,19,art.sub,false,65);
            art.number(c,odo,x+72,y,32,art.ink,false);
            art.number(c,"km",x+b-40,y+4,20,art.ink,false);
        }
    }
}
