package io.github.ybshayu.ns.ui.home;

import io.github.ybshayu.ns.ui.home.CockpitLayout.Box;

/** Host-side regression checks for the three landscape home layouts. */
public final class CockpitLayoutTest {
    private static void check(boolean valid, String label) {
        if (!valid) throw new AssertionError(label);
    }
    public static void main(String[] args) {
        CockpitLayout l = new CockpitLayout();
        int[][] sizes = {{800,480},{1024,600},{1024,768},{1280,480},{1280,720},
                         {1920,1080},{1920,720},{2560,720},{1366,768},{960,540}};
        for (int[] size : sizes) {
            float scale = Math.min(size[0]/1280f, size[1]/720f);
            int w = Math.round(size[0]/scale), h = Math.round(size[1]/scale);
            String screen = size[0]+"x"+size[1];
            check(Math.abs(w*scale-size[0]) <= 1 && Math.abs(h*scale-size[1]) <= 1, screen);
            for (int page=0; page<3; page++) {
                String label = screen+" page "+page;
                l.fit(page,w,h);
                check(l.status==(page==2?0:CockpitLayout.STATUS_HEIGHT),label+" top bar");
                Box[] panels = page==2 ? new Box[]{l.dock} : new Box[]{l.dock,l.car,l.audio,l.weather};
                for (int i=0; i<panels.length; i++) {
                    Box a=panels[i];
                    check(a.w>0 && a.h>0 && a.x>=0 && a.y>=l.status &&
                          a.right()<=w && a.bottom()<=h, label+" bounds");
                    for (int j=0; j<i; j++) {
                        Box b=panels[j];
                        check(a.right()<=b.x || b.right()<=a.x || a.bottom()<=b.y ||
                              b.bottom()<=a.y, label+" overlap");
                    }
                }
                check(h-l.dock.bottom()==(page==0?10:page==1?13:12),label+" dock bottom margin");
                if(page!=1){
                    int tileHeight=40+4+23;
                    int top=(l.dock.h-tileHeight)/2+CockpitLayout.DOCK_TILE_OFFSET;
                    check(top==(page==0?13:16)&&l.dock.h-top-tileHeight>=8,label+" lowered content fits");
                    if(page==0)check(l.dock.y-l.audio.bottom()==16,label+" card clearance");
                }
                for(int slots=5;slots<=6;slots++){
                    int icons=CockpitLayout.dockIcons(page,slots);
                    int fixed=CockpitLayout.fixedDockIcons(page);
                    check(fixed==(page==0?3:1)&&icons-fixed==slots-1,label+" fixed actions preserve app count");
                    int length=page==1?l.dock.h-24:page==2?l.dock.right()-l.audio.right()-20:l.dock.w;
                    check(length/icons>=(page==1?80:112),label+" shortcut size");
                }
                if (page==2) {
                    check(l.car.w==0 && l.weather.w==0 && l.audio.x>=l.dock.x &&
                          l.audio.y==l.dock.y && l.audio.h==l.dock.h &&
                          l.dock.right()-l.audio.right()-20>=5*88, label+" cover");
                } else {
                    check(l.weather.right()==w-14 && l.car.y==l.status &&
                          l.audio.h>=300 && l.audio.w>=360, label+" card size");
                }
            }
        }
        for(int slots=5;slots<=6;slots++){
            int count=CockpitLayout.dockIcons(0,slots);
            check(count==slots+2,"daily dock has seven or eight icons");
            for(int width=1252;width<=3200;width++){
                int cell=CockpitLayout.dailyDockCell(width,slots);
                int group=cell*CockpitLayout.fixedDockIcons(0);
                int used=group+(slots-1)*cell;
                int left=(width-used)/2,right=width-used-left;
                check(cell>=156&&left>=0&&right>=0&&Math.abs(left-right)<=1&&width-used<count,
                        "daily dock fits with balanced margins");
                int previous=0;
                for(int i=0;i<count;i++){
                    int start=left+(i<3?i*cell:group+(i-3)*cell);
                    int centre=start+cell/2;
                    if(i>0)check(centre-previous==cell,"uniform icon spacing across fixed group");
                    if(i==3)check(Math.abs(previous+centre-2*(left+group))<=1,"divider centred");
                    previous=centre;
                }
            }
        }
        System.out.println("CockpitLayout OK, "+sizes.length+" screens x 3 pages, 3898 daily dock layouts");
    }
}
