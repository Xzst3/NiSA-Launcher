package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.TextView;
import io.github.ybshayu.ns.ui.AppLabelSizes;

/** A dialog inside the scaled launcher, including on devices with broken system dialogs. */
final class HomeMenu extends FrameLayout {
    private static final int CELL_HEIGHT=66, GAP=10;
    private final AppLabelSizes sizes;
    interface Icons { android.graphics.drawable.Drawable get(int index); }
    private GridView choices;
    private Icons source;
    void refreshIcons(){
        if(source==null||choices==null)return;
        // The old ScrollView requested icons for every installed package, even offscreen.
        for(int i=0;i<choices.getChildCount();i++){
            Cell cell=(Cell)choices.getChildAt(i);
            if(cell.icon!=null&&cell.icon.getDrawable()==null)
                cell.icon.setImageDrawable(source.get(cell.index));
        }
    }
    private final class Cell extends LinearLayout {
        final TextView label;
        final ImageView icon;
        int index=-1;
        Cell(Context c,boolean withIcon){
            super(c);
            setLayoutParams(new AbsListView.LayoutParams(-1,CELL_HEIGHT));
            setGravity(Gravity.CENTER_VERTICAL);
            setBaselineAligned(false);
            label=text("",sizes.drawer-1,0xfff4f8ff);
            icon=withIcon?new ImageView(c):null;
            if(withIcon){
                setPadding(18,0,8,0);
                icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                addView(icon,42,42);
                label.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
                label.setPadding(14,0,0,0);
            }else label.setPadding(9,0,9,0);
            addView(label,new LinearLayout.LayoutParams(0,-1,1));
        }
        void bind(int position,String title,int selected,Icons icons){
            if(index!=position){
                if(index<0||index==selected||position==selected)
                    setBackground(feedback(position==selected?0xff276ac0:0x14ffffff,0xff317edd,15));
                index=position;
                label.setText(title);
                if(icon!=null)icon.setImageDrawable(icons.get(position));
            }else if(icon!=null&&icon.getDrawable()==null)icon.setImageDrawable(icons.get(position));
        }
    }
    interface Pick { void select(int i); }
    private final HomeScreen home;
    HomeMenu(Context c, HomeScreen home) {
        super(c);
        this.home=home;
        DisplayMetrics display=c.getResources().getDisplayMetrics();
        sizes=new AppLabelSizes(display.widthPixels,display.heightPixels);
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
        source=null;choices=null;removeAllViews();setVisibility(GONE);home.touchCover();return true;
    }
    void show(String title,String[] items,int cols,int selected,final Pick action){
        show(title,items,cols,selected,null,action);
    }
    void show(String title,final String[] items,int cols,final int selected,final Icons icons,final Pick action){
        source=icons;
        removeAllViews();
        Context c=getContext();
        LinearLayout card=new LinearLayout(c);card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(20,14,20,22);card.setClickable(true);
        card.setBackground(home.windowGlass());
        LinearLayout top=new LinearLayout(c);
        top.setBaselineAligned(false);
        TextView heading=text(title,sizes.drawer+2,0xffffffff);heading.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);
        heading.setPadding(12,0,0,0);
        top.addView(heading,new LinearLayout.LayoutParams(0,64,1));
        final GridView current=new GridView(c);
        TextView done=text("关闭",sizes.drawer-1,0xff97c9ff);
        done.setOnClickListener(new OnClickListener(){public void onClick(View v){if(choices==current)close();}});
        top.addView(done,100,64);card.addView(top);
        choices=current;
        choices.setNumColumns(cols);
        choices.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        choices.setPadding(GAP/2,GAP/2,GAP/2,GAP/2);
        choices.setHorizontalSpacing(GAP);
        choices.setVerticalSpacing(GAP);
        choices.setVerticalScrollBarEnabled(false);
        choices.setSelector(new android.graphics.drawable.ColorDrawable(0));
        choices.setAdapter(new BaseAdapter(){
            public int getCount(){return items.length;}
            public String getItem(int position){return items[position];}
            public long getItemId(int position){return position;}
            public View getView(int position,View convert,ViewGroup parent){
                Cell cell=convert==null?new Cell(parent.getContext(),icons!=null):(Cell)convert;
                cell.bind(position,items[position],selected,icons);
                return cell;
            }
        });
        choices.setOnItemClickListener(new AdapterView.OnItemClickListener(){
            public void onItemClick(AdapterView<?> parent,View view,int index,long id){
                if(parent==choices&&close())action.select(index);
            }
        });
        card.addView(choices,-1,Math.min((items.length+cols-1)/cols,7)*(CELL_HEIGHT+GAP));
        addView(card,new FrameLayout.LayoutParams(cols>=4?930:cols==1?528:740,-2,Gravity.CENTER));
        setVisibility(VISIBLE);
        card.setTranslationY(14);card.animate().translationY(0).setDuration(165).start();
    }
}
