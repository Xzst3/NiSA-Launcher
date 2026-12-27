package io.github.ybshayu.ns;

import android.content.Intent;
import android.os.Bundle;

import io.github.ybshayu.ns.preview.TrafficReplay;
import io.github.ybshayu.ns.ui.page.SettingsPage;

/** Compiled only for the standalone trafficpreview APK. */
public final class TrafficPreviewActivity extends HomeActivity {
    private TrafficReplay replay;

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        replay=new TrafficReplay(this,hub,stage,new TrafficReplay.Listener(){
            public void onRefresh(){refresh();}
            public void onHomePage(int page){select(page,true);}
        });
        handlePreviewOptions(getIntent());
        replay.handleIntent(getIntent());
        if(saved==null&&getIntent()!=null)select(getIntent().getIntExtra("page",-1),false);
    }
    private void select(int page,boolean animate){
        if(page<0||page>2)return;
        showPage(-1);
        home.setPage(page,animate);
        updateTopbarTheme();
        refresh();
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        if(intent==null||intent.hasCategory(Intent.CATEGORY_HOME))return;
        setIntent(intent);
        select(intent.getIntExtra("page",-1),true);
        replay.handleIntent(intent);
        refresh();
    }
    @Override protected void onResume(){super.onResume();replay.resume();}
    @Override protected void onPause(){replay.pause();super.onPause();}
    @Override protected void onDestroy(){if(replay!=null)replay.destroy();super.onDestroy();}

    private void handlePreviewOptions(Intent intent) {
        if (intent == null) return;
        final boolean reset = intent.getBooleanExtra("resetColors", false);
        final boolean changelog = intent.getBooleanExtra("openChangelog", false);
        if (reset || changelog) stage.postDelayed(new Runnable() {
            public void run() {
                SettingsPage settings = (SettingsPage) ensurePage(PAGE_SETTINGS);
                if (reset) settings.resetAllColors();
                if (changelog) {
                    showPage(PAGE_SETTINGS);
                    settings.showChangelogForDebug();
                }
            }
        }, 900);
    }
}
