package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** A dialog inside the scaled launcher, including on devices with broken system dialogs. */
final class HomeMenu extends FrameLayout {
    interface Icons { android.graphics.drawable.Drawable get(int index); }
    private Icons source;
    private final java.util.ArrayList<android.widget.ImageView> pictures=new java.util.ArrayList<android.widget.ImageView>();
    void refreshIcons(){
        if(source==null)return;
        for(int i=0;i<pictures.size();i++){
            android.widget.ImageView target=pictures.get(i);
            if(target.getDrawable()==null)target.setImageDrawable(source.get(i));
        }
    }
    interface Pick { void select(int i); }
    private final HomeScreen home;
    HomeMenu(Context c, HomeScreen home) {
        super(c);
        this.home=home;
        setBackgroundColor(0x88040b17);
        setOnClickListener(new OnClickListener(){public void onClick(View v){close();}});
        setVisibility(GONE);
    }
    static GradientDrawable round(int color,int radius) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);d.setCornerRadius(radius);return d;
    }
    static StateListDrawable feedback(int color,int press,int radius){
        StateListDrawable d=new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_pressed},round(press,radius));
        d.addState(new int[]{},round(color,radius));return d;
    }
    private TextView text(String name,int size,int color){
        TextView t=new TextView(getContext());
        t.setTextColor(color);t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX,size);
        t.setTypeface(Typeface.DEFAULT_BOLD);t.setText(name);
        t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);t.setIncludeFontPadding(false);
        return t;
    }
    boolean close(){
        if(getVisibility()!=VISIBLE)return false;
        source=null;pictures.clear();removeAllViews();setVisibility(GONE);home.touchCover();return true;
    }
    void show(String title,String[] items,int cols,int selected,final Pick action){
        show(title,items,cols,selected,null,action);
    }
    void show(String title,String[] items,int cols,int selected,Icons icons,final Pick action){
        source=icons;pictures.clear();
        removeAllViews();
        Context c=getContext();
        LinearLayout card=new LinearLayout(c);card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(20,14,20,22);card.setClickable(true);
        card.setBackground(home.windowGlass());
        LinearLayout top=new LinearLayout(c);
        TextView heading=text(title,24,0xffffffff);heading.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);
        heading.setPadding(12,0,0,0);
        top.addView(heading,new LinearLayout.LayoutParams(0,64,1));
        TextView done=text("关闭",18,0xff97c9ff);
        done.setOnClickListener(new OnClickListener(){public void onClick(View v){close();}});
        top.addView(done,88,64);card.addView(top);
        ScrollView scroller=new ScrollView(c);
        LinearLayout list=new LinearLayout(c);list.setOrientation(LinearLayout.VERTICAL);
        scroller.addView(list,new ScrollView.LayoutParams(-1,-2));
        int n=(items.length+cols-1)/cols;
        for(int row=0;row<n;row++){
            LinearLayout group=new LinearLayout(c);
            for(int k=0;k<cols;k++){
                final int index=row*cols+k;
                TextView item=text(index<items.length?items[index]:"",19,0xfff4f8ff);
                item.setPadding(9,0,9,0);
                View cell=item;
                if(index>=items.length)item.setVisibility(INVISIBLE);
                else if(icons!=null){
                    LinearLayout rowItem=new LinearLayout(c);rowItem.setGravity(Gravity.CENTER_VERTICAL);
                    rowItem.setPadding(18,0,8,0);
                    android.widget.ImageView iv=new android.widget.ImageView(c);
                    iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                    pictures.add(iv);rowItem.addView(iv,36,36);
                    item.setPadding(14,0,0,0);item.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
                    rowItem.addView(item,new LinearLayout.LayoutParams(0,-1,1));cell=rowItem;
                }
                cell.setBackground(feedback(index==selected?0xff276ac0:0x14ffffff,0xff317edd,15));
                cell.setOnClickListener(new OnClickListener(){
                    public void onClick(View v){close();action.select(index);}
                });
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,60,1);
                lp.setMargins(5,5,5,5);group.addView(cell,lp);
            }
            list.addView(group);
        }
        refreshIcons();
        card.addView(scroller,-1,Math.min(n,7)*70);
        addView(card,new FrameLayout.LayoutParams(cols>=4?930:cols==1?482:604,-2,Gravity.CENTER));
        setVisibility(VISIBLE);
        card.setTranslationY(14);card.animate().translationY(0).setDuration(165).start();
    }
}
