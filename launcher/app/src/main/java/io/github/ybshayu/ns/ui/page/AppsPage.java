package io.github.ybshayu.ns.ui.page;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import io.github.ybshayu.ns.ui.AppDrag;
import io.github.ybshayu.ns.ui.AppOrder;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.ybshayu.ns.data.AppRepo;
import io.github.ybshayu.ns.data.Prefs;
import io.github.ybshayu.ns.ui.IconPaths;
import io.github.ybshayu.ns.ui.IconView;
import io.github.ybshayu.ns.ui.Ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/** One drawer for launching, searching, arranging and restoring applications. */
public class AppsPage extends Page implements AppRepo.Listener {
    public interface Listener {
        void onApp(String pkg, String label);
        void onFavChanged();
        void onDrawerDrag(String pkg);
    }

    private static final int WHITE = 0xfff8faff;
    private static final int MUTED = 0xffbdcce0;
    private static final int ACCENT = 0xff246ed5;
    private static final String HIDE = "M3 3L21 21M4 8L1.5 12C4 16 8 19 14 19M8 6C14 4 20 8 22.5 12L19.5 16M9 10C7 14 11 17 14 15";
    private static final String MOVE = "M3 8H20L16 4M21 16H4L8 20";
    private static final String[] CATEGORIES = {"全部", "常用", "下载", "系统"};

    private final AppRepo repo;
    private final Prefs prefs;
    private final List<AppRepo.Entry> visible = new ArrayList<AppRepo.Entry>();
    private final TextView[] segments = new TextView[CATEGORIES.length];
    private final DrawerGrid grid;
    private final DrawerAdapter adapter = new DrawerAdapter();
    private final LinearLayout categories, tools, searchBox, organise, toolRow;
    private final EditText input;
    private final IconView clear, organiseIcon;
    private final View spacer;
    private final TextView empty, organiseText, editingHint, hiddenButton;
    private Listener listener;
    private int category;
    private boolean editing, hidden;
    private String selected;
    private FrameLayout menu;
    private ImageView menuIcon;
    private AppRepo.Entry menuApp;

    private final Drawable menuBackground;

    public AppsPage(Context c, AppRepo repo, Prefs prefs, Drawable menuBackground) {
        super(c, "应用", "");
        this.menuBackground=menuBackground;
        this.repo=repo;
        this.prefs=prefs;
        toolRow=Ui.row(c);
        toolRow.setGravity(Gravity.CENTER_VERTICAL);
        toolRow.setFocusableInTouchMode(true);
        body.addView(toolRow,Ui.lpm(-1,62,0,14,6,14,10));

        categories=Ui.row(c);
        categories.setGravity(Gravity.CENTER_VERTICAL);
        categories.setPadding(5,5,5,5);
        categories.setBackground(Ui.glass(29,0x1fffffff,0));
        for(int index=0;index<CATEGORIES.length;index++){
            final int id=index;
            TextView tab=label(CATEGORIES[index],21,MUTED);
            tab.setOnClickListener(new OnClickListener(){
                public void onClick(View v){
                    closeKeyboard();
                    category=id;
                    update(true);
                }
            });
            categories.addView(tab,Ui.lp(0,-1,1));
            segments[index]=tab;
        }
        toolRow.addView(categories,Ui.lp(520,58));

        tools=Ui.row(c);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        editingHint=label("",20,MUTED);
        editingHint.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);
        tools.addView(editingHint,Ui.lp(0,-1,1));
        hiddenButton=label("",20,WHITE);
        hiddenButton.setBackground(button(0x20ffffff,26));
        hiddenButton.setOnClickListener(new OnClickListener(){
            public void onClick(View v){
                selected=null;
                hidden=!hidden;
                update(true);
            }
        });
        tools.addView(hiddenButton,Ui.lp(166,54));
        toolRow.addView(tools,Ui.lp(0,-1,1));
        spacer=Ui.spacer(c);
        toolRow.addView(spacer);

        searchBox=Ui.row(c);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setPadding(18,0,5,0);
        searchBox.setBackground(Ui.glass(28,0x20ffffff,0));
        searchBox.addView(Ui.icon(c,IconPaths.SEARCH,26,MUTED),Ui.lp(26,26));
        input=new EditText(c);
        input.setBackground(null);
        input.setSingleLine(true);
        input.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);
        input.setTextSize(TypedValue.COMPLEX_UNIT_PX,20);
        input.setHint("搜索应用");
        input.setTextColor(WHITE);
        input.setHintTextColor(MUTED);
        input.setPadding(12,0,0,0);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        searchBox.addView(input,Ui.lp(0,-1,1));
        clear=Ui.icon(c,IconPaths.CROSS,24,WHITE);
        clear.setContentDescription("清除搜索");
        clear.setVisibility(INVISIBLE);
        FrameLayout clearButton=Ui.frame(c);
        clearButton.addView(clear,Ui.flGravity(24,24,Gravity.CENTER));
        searchBox.addView(clearButton,Ui.lp(48,-1));
        searchBox.setOnClickListener(new OnClickListener(){
            public void onClick(View v){
                input.requestFocus();
                InputMethodManager ime=keyboard();
                if(ime!=null)ime.showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);
            }
        });
        clearButton.setOnClickListener(new OnClickListener(){
            public void onClick(View v){
                if(input.length()>0)input.setText("");
                else searchBox.performClick();
            }
        });
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){
                clear.setVisibility(s.length()>0?VISIBLE:INVISIBLE);
                update(true);
            }
        });
        input.setOnEditorActionListener(new TextView.OnEditorActionListener(){
            public boolean onEditorAction(TextView v,int action,KeyEvent event){
                if(action!=EditorInfo.IME_ACTION_SEARCH && action!=EditorInfo.IME_NULL)return false;
                closeKeyboard();return true;
            }
        });
        toolRow.addView(searchBox,Ui.lp(292,56));

        organise=Ui.row(c);
        organise.setGravity(Gravity.CENTER);
        organiseIcon=Ui.icon(c,IconPaths.SLIDERS,25,WHITE);
        organise.addView(organiseIcon,Ui.lpm(25,25,0,0,0,9,0));
        organiseText=label("整理",21,WHITE);
        organise.addView(organiseText);
        organise.setOnClickListener(new OnClickListener(){
            public void onClick(View v){setArrangeMode(!editing);}
        });
        toolRow.addView(organise,Ui.lpm(130,56,0,16,0,0,0));

        FrameLayout pane=Ui.frame(c);
        body.addView(pane,Ui.lp(-1,0,1));
        grid=new DrawerGrid(c);
        grid.setAdapter(adapter);
        pane.addView(grid,Ui.flp(-1,-1));
        empty=label("",22,MUTED);
        pane.addView(empty,Ui.flGravity(-1,80,Gravity.CENTER));
        update(true);
    }

    private TextView label(String text,int size,int color){
        TextView t=Ui.text(getContext(),text,size,color,true);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private static StateListDrawable button(int color,int radius){
        StateListDrawable state=new StateListDrawable();
        state.addState(new int[]{android.R.attr.state_pressed},Ui.glass(radius,0x465bafff,0));
        state.addState(new int[0],Ui.glass(radius,color,0));
        return state;
    }

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        repo.addListener(this);
        update(false);
    }

    @Override protected void onDetachedFromWindow(){
        repo.removeListener(this);
        super.onDetachedFromWindow();
    }

    public void setListener(Listener l){listener=l;}

    private InputMethodManager keyboard(){
        return (InputMethodManager)getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
    }

    private void closeKeyboard(){
        if(!input.hasFocus())return;
        InputMethodManager ime=keyboard();
        if(ime!=null)ime.hideSoftInputFromWindow(input.getWindowToken(),0);
        input.clearFocus();
        if(isShown())toolRow.requestFocus();
    }

    public boolean hasOverlay(){
        return grid.drag.active()||menu!=null||editing||input.hasFocus()||input.length()>0;
    }

    public boolean closeTop(){
        if(grid.drag.active()){grid.drag.cancel();return true;}
        if(menu!=null){dismissUninstallOverlay();return true;}
        if(hidden){hidden=false;update(true);return true;}
        if(selected!=null){selected=null;update(false);return true;}
        if(editing){setArrangeMode(false);return true;}
        if(input.hasFocus()||input.length()>0){
            closeKeyboard();input.setText("");return true;
        }
        return false;
    }

    public void exitArrange(){
        grid.drag.cancel();
        dismissUninstallOverlay();
        closeKeyboard();
        if(input.length()>0)input.setText("");
        if(editing)setArrangeMode(false);
    }

    public void setArrangeMode(boolean on){
        dismissUninstallOverlay();
        closeKeyboard();
        if(on && input.length()!=0)input.setText("");
        editing=on;
        hidden=false;
        selected=null;
        update(true);
    }

    private static String name(AppRepo.Entry app){
        String text=app.label==null?"":app.label.trim();
        return text.length()==0||text.equals(app.pkg)?"未命名应用":text;
    }

    /** A package may have multiple launch aliases. Keep just the first one, in repo order. */
    private LinkedHashMap<String,AppRepo.Entry> ordered(){
        LinkedHashMap<String,AppRepo.Entry> apps=new LinkedHashMap<String,AppRepo.Entry>();
        LinkedHashMap<String,AppRepo.Entry> ordered=new LinkedHashMap<String,AppRepo.Entry>();
        for(AppRepo.Entry item:repo.apps())if(!apps.containsKey(item.pkg))apps.put(item.pkg,item);
        for(String pkg:prefs.getAppOrder()){
            AppRepo.Entry item=apps.remove(pkg);
            if(item!=null)ordered.put(pkg,item);
        }
        ordered.putAll(apps);
        return ordered;
    }

    @Override public void onAppsChanged(){
        // Icon completions are ordinary repository events. Leave the active dialog and scroll alone.
        if(menuApp!=null){
            AppRepo.Entry current=ordered().get(menuApp.pkg);
            if(current==null)dismissUninstallOverlay();
            else showIcon(menuIcon,current);
        }
        update(false);
    }

    private void update(boolean first){
        grid.drag.cancel();
        List<String> ignored=prefs.getHiddenApps();
        List<String> fav=prefs.getFavApps();
        String query=editing?"":input.getText().toString().trim().toLowerCase(Locale.ROOT);
        int countHidden=0;
        visible.clear();
        for(AppRepo.Entry item:ordered().values()){
            boolean excluded=ignored.contains(item.pkg);
            if(excluded)countHidden++;
            if(hidden!=excluded)continue;
            if(!editing){
                if(category==1&&!fav.contains(item.pkg))continue;
                if(category==2&&item.system)continue;
                if(category==3&&!item.system)continue;
                if(!name(item).toLowerCase(Locale.ROOT).contains(query))continue;
            }
            visible.add(item);
        }
        if(selected!=null){
            boolean found=false;
            for(AppRepo.Entry app:visible)if(selected.equals(app.pkg)){found=true;break;}
            if(!found)selected=null;
        }
        for(int i=0;i<segments.length;i++){
            segments[i].setBackground(button(i==category?ACCENT:0,24));
            segments[i].setSelected(i==category);
            segments[i].setTextColor(i==category?WHITE:MUTED);
        }
        categories.setVisibility(editing?GONE:VISIBLE);
        searchBox.setVisibility(editing?GONE:VISIBLE);
        tools.setVisibility(editing?VISIBLE:GONE);
        // Avoid a second weighted spacer when the editing tools occupy the entire row.
        spacer.setVisibility(editing?GONE:VISIBLE);
        organiseIcon.setPath(editing?IconPaths.CHECK:IconPaths.SLIDERS,24,24,2);
        organiseText.setText(editing?"完成":"整理");
        organise.setBackground(button(editing?ACCENT:0x1fffffff,28));
        hiddenButton.setText(hidden?"返回整理":"已隐藏  "+countHidden);
        editingHint.setText(hidden?"点按应用恢复显示":selected==null?"长按拖动，或点两个应用交换":"再选一个应用交换位置");
        String msg;
        if(hidden)msg="没有隐藏的应用";
        else if(query.length()>0)msg="没有匹配的应用";
        else if(!editing&&category==1)msg="长按应用，选择「设为常用」";
        else if(!editing&&category==2)msg="还没有下载应用";
        else if(!editing&&category==3)msg="没有可显示的系统应用";
        else msg=countHidden>0?"可在「整理」中恢复隐藏的应用":"没有可打开的应用";
        empty.setText(msg);
        empty.setVisibility(visible.isEmpty()?VISIBLE:GONE);
        adapter.notifyDataSetChanged();
        if(first&&!visible.isEmpty())grid.setSelection(0);
    }

    private final class DrawerGrid extends GridView {
        private int cols=6,cellHeight=168,iconSize=84;
        private final AppDrag drag=new AppDrag(this,0){
            protected void started(int position){
                if(listener!=null&&position<visible.size())listener.onDrawerDrag(visible.get(position).pkg);
            }
            protected void stopped(){if(listener!=null)listener.onDrawerDrag(null);}
            protected void drop(int from,int to){
                ArrayList<String> order=new ArrayList<String>(ordered().keySet());
                ArrayList<String> subset=new ArrayList<String>();
                for(AppRepo.Entry app:visible)subset.add(app.pkg);
                if(AppOrder.moveVisible(order,subset,from,to)){
                    prefs.setAppOrder(order);
                    selected=null;update(false);
                }
            }
            protected void menu(int index){
                if(!editing&&index<visible.size())openMenu(visible.get(index));
            }
        };
        @Override public boolean dispatchTouchEvent(MotionEvent e){
            return drag.handle(e)||super.dispatchTouchEvent(e);
        }
        @Override protected boolean drawChild(Canvas c,View child,long time){
            if(!drag.active())return super.drawChild(c,child,time);
            c.save();
            try{return drag.position(c,child)&&super.drawChild(c,child,time);}
            finally{c.restore();}
        }
        @Override protected void dispatchDraw(Canvas c){
            drag.beforeDraw();super.dispatchDraw(c);drag.draw(c);
        }
        @Override protected void onDetachedFromWindow(){
            drag.cancel();super.onDetachedFromWindow();
        }
        DrawerGrid(Context context){
            super(context);
            setVerticalScrollBarEnabled(false);
            setOverScrollMode(OVER_SCROLL_NEVER);
            setSelector(new ColorDrawable(0));
            setStretchMode(STRETCH_COLUMN_WIDTH);
            setHorizontalSpacing(8);
            setVerticalSpacing(8);
            setNumColumns(6);
        }
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
            super.onSizeChanged(w,h,oldw,oldh);
            if(w<1||h<1)return;
            // Keep every row anchored at the same origin across searches and filters.
            int columns=Math.max(4,Math.min(10,w/196));
            if(columns!=cols){cols=columns;setNumColumns(cols);}
            cellHeight=Math.max(147,Math.min(178,(h-42)/3));
            iconSize=cellHeight<158?76:90;
            setPadding(14,10,14,10);
        }
    }

    private final class DrawerAdapter extends BaseAdapter {
        public int getCount(){return visible.size();}
        public AppRepo.Entry getItem(int i){return visible.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int pos,View convert,ViewGroup parent){
            Tile tile=convert instanceof Tile?(Tile)convert:new Tile();
            tile.bind(getItem(pos));
            return tile;
        }
    }

    /** Never attach the cached drawable to a view: Android drawables own a single callback. */
    private void showIcon(ImageView target,AppRepo.Entry app){
        Drawable d=repo.iconOf(app);
        if(d==null){target.setImageDrawable(null);return;}
        Drawable.ConstantState state=d.getConstantState();
        Drawable icon;
        if(state!=null){
            icon=state.newDrawable(getResources()).mutate();
        }else{
            Rect old=new Rect(d.getBounds());
            Bitmap copy=Bitmap.createBitmap(144,144,Bitmap.Config.ARGB_8888);
            try{
                d.setBounds(0,0,144,144);
                d.draw(new Canvas(copy));
            }finally{d.setBounds(old);}
            icon=new BitmapDrawable(getResources(),copy);
        }
        icon.setFilterBitmap(true);
        target.setImageDrawable(icon);
    }

    private final class Tile extends FrameLayout {
        private final ImageView picture;
        private final TextView title;
        private final FrameLayout badge;
        private AppRepo.Entry item;
        Tile(){
            super(AppsPage.this.getContext());
            Context c=getContext();
            LinearLayout stack=Ui.col(c);
            stack.setGravity(Gravity.CENTER);
            picture=new ImageView(c);
            picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
            stack.addView(picture,Ui.lp(84,84));
            title=label("",21,WHITE);
            title.setTextColor(WHITE);
            title.setPadding(5,0,5,0);
            stack.addView(title,Ui.lpm(-1,31,0,0,12,0,0));
            addView(stack,Ui.flp(-1,-1));
            badge=Ui.frame(c);
            badge.setContentDescription("隐藏应用");
            IconView minus=Ui.icon(c,"M6 12H18",26,WHITE);
            minus.setBackground(Ui.oval(0xff42566e,0x99ffffff));
            badge.addView(minus,Ui.flGravity(30,30,Gravity.CENTER));
            badge.setOnClickListener(new OnClickListener(){
                public void onClick(View v){if(editing&&!hidden)changeHidden(item,true);}
            });
            addView(badge,Ui.flpm(48,48,Gravity.RIGHT|Gravity.TOP,0,1,3,0));
            setOnClickListener(new OnClickListener(){
                public void onClick(View v){
                    closeKeyboard();
                    if(hidden)changeHidden(item,false);
                    else if(editing)exchange(item.pkg);
                    else if(listener!=null)listener.onApp(item.pkg,name(item));
                }
            });
            setOnLongClickListener(new OnLongClickListener(){
                public boolean onLongClick(View v){
                    if(!hidden)grid.drag.begin(v);
                    return true;
                }
            });
        }
        void bind(AppRepo.Entry entry){
            item=entry;
            boolean active=entry.pkg.equals(selected);
            // Keep AbsListView's private recycle/attach flags on the first measured tile.
            ViewGroup.LayoutParams lp=getLayoutParams();
            if(lp==null)setLayoutParams(new AbsListView.LayoutParams(-1,grid.cellHeight));
            else if(lp.height!=grid.cellHeight){ lp.height=grid.cellHeight;requestLayout(); }
            picture.setLayoutParams(Ui.lp(grid.iconSize,grid.iconSize));
            title.setText(name(entry));
            setSelected(active);
            setBackground(button(active?0x663076cb:0,24));
            badge.setVisibility(editing&&!hidden?VISIBLE:GONE);
            showIcon(picture,entry);
        }
    }

    private void exchange(String pkg){
        if(selected==null){selected=pkg;update(false);return;}
        if(!selected.equals(pkg)){
            ArrayList<String> order=new ArrayList<String>(ordered().keySet());
            int a=order.indexOf(selected),b=order.indexOf(pkg);
            if(a>=0&&b>=0){
                order.set(a,pkg);order.set(b,selected);
                prefs.setAppOrder(order);
            }
        }
        selected=null;
        update(false);
    }

    private void changeHidden(AppRepo.Entry app,boolean hide){
        ArrayList<String> list=prefs.getHiddenApps();
        if(hide&&!list.contains(app.pkg))list.add(app.pkg);
        if(!hide)list.remove(app.pkg);
        prefs.setHiddenApps(list);
        selected=null;
        update(false);
        if(listener!=null)listener.onFavChanged();
        if(host!=null)host.toast((hide?"已隐藏 ":"已恢复 ")+name(app));
    }

    public void dismissUninstallOverlay(){
        if(menu!=null)removeView(menu);
        menu=null;menuApp=null;menuIcon=null;
    }

    private void openMenu(final AppRepo.Entry item){
        closeKeyboard();
        dismissUninstallOverlay();
        Context c=getContext();
        menuApp=item;
        menu=Ui.frame(c);
        menu.setBackgroundColor(0x94040b18);
        menu.setOnClickListener(new OnClickListener(){
            public void onClick(View v){dismissUninstallOverlay();}
        });

        LinearLayout panel=Ui.col(c);
        panel.setClickable(true);
        panel.setPadding(24,22,24,25);
        panel.setBackground(menuBackground);
        LinearLayout head=Ui.row(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        menuIcon=new ImageView(c);
        menuIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        showIcon(menuIcon,item);
        head.addView(menuIcon,Ui.lpm(68,68,0,6,0,18,0));
        TextView title=label(name(item),25,WHITE);
        title.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
        head.addView(title,Ui.lp(0,-2,1));
        FrameLayout cancel=Ui.frame(c);
        cancel.setContentDescription("关闭");
        cancel.setBackground(button(0x14ffffff,24));
        cancel.addView(Ui.icon(c,IconPaths.CROSS,26,WHITE),Ui.flGravity(26,26,Gravity.CENTER));
        cancel.setOnClickListener(new OnClickListener(){
            public void onClick(View v){dismissUninstallOverlay();}
        });
        head.addView(cancel,Ui.lp(48,48));
        panel.addView(head,Ui.lp(-1,78));

        LinearLayout actions=Ui.row(c);
        boolean fav=prefs.isFav(item.pkg);
        addAction(actions,fav?IconPaths.CHECK:IconPaths.PIN,fav?"取消常用":"设为常用",WHITE,new OnClickListener(){
            public void onClick(View v){
                dismissUninstallOverlay();
                boolean added=prefs.toggleFav(item.pkg);
                update(false);
                if(listener!=null)listener.onFavChanged();
                if(host!=null)host.toast(added?"已设为常用":"已取消常用");
            }
        });
        addAction(actions,MOVE,"换位",WHITE,new OnClickListener(){
            public void onClick(View v){
                setArrangeMode(true);
                exchange(item.pkg);
                for(int i=0;i<visible.size();i++)if(item.pkg.equals(visible.get(i).pkg)){
                    grid.setSelection(i);break;
                }
            }
        });
        addAction(actions,HIDE,"隐藏",WHITE,new OnClickListener(){
            public void onClick(View v){
                dismissUninstallOverlay();
                changeHidden(item,true);
            }
        });
        if(!item.system){
            addAction(actions,IconPaths.TRASH,"卸载",0xffffa49c,new OnClickListener(){
                public void onClick(View v){
                    dismissUninstallOverlay();
                    try{
                        AppRepo.openSystemUninstaller(getContext(),item.pkg);
                    }catch(RuntimeException ex){
                        if(host!=null)host.toast("无法打开系统卸载界面");
                    }
                }
            });
        }
        panel.addView(actions,Ui.lpm(-1,106,0,0,21,0,0));
        menu.addView(panel,Ui.flGravity(item.system?520:664,-2,Gravity.CENTER));
        addView(menu,Ui.flp(-1,-1));
        panel.setTranslationY(12);
        panel.animate().translationY(0).setDuration(150).start();
    }

    private void addAction(LinearLayout parent,String path,String text,int color,OnClickListener click){
        Context c=getContext();
        LinearLayout action=Ui.col(c);
        action.setGravity(Gravity.CENTER);
        action.setBackground(button(0x14ffffff,19));
        action.addView(Ui.icon(c,path,31,color),Ui.lp(31,31));
        action.addView(label(text,19,color),Ui.lpm(-1,-2,0,0,9,0,0));
        action.setOnClickListener(click);
        parent.addView(action,Ui.lpm(0,-1,1,parent.getChildCount()==0?0:10,0,0,0));
    }
}
