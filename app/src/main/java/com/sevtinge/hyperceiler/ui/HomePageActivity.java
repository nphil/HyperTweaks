package com.sevtinge.hyperceiler.ui;


import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import com.sevtinge.hyperceiler.R;
import com.sevtinge.hyperceiler.about.AboutPageFragment;
import com.sevtinge.hyperceiler.about.AboutSettingsFragment;
import com.sevtinge.hyperceiler.common.log.AndroidLog;
import com.sevtinge.hyperceiler.common.utils.AppSettingsStore;
import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.common.utils.shell.IResult;
import com.sevtinge.hyperceiler.dashboard.base.ActivityCallback;
import com.sevtinge.hyperceiler.home.HomePageFragment;
import com.sevtinge.hyperceiler.home.IconTitleLoader;
import com.sevtinge.hyperceiler.home.adapter.HomeContentAdapter;
import com.sevtinge.hyperceiler.home.SubSettingLauncher;
import com.sevtinge.hyperceiler.home.manager.PageDecorator;
import com.sevtinge.hyperceiler.hypertweaks.SectionPane;
import com.sevtinge.hyperceiler.home.task.AppInitializer;
import com.sevtinge.hyperceiler.log.LogManager;
import com.sevtinge.hyperceiler.log.XposedLogLoader;
import com.sevtinge.hyperceiler.home.widget.NavigationStyle;
import com.sevtinge.hyperceiler.home.widget.SwitchManager;
import com.sevtinge.hyperceiler.home.widget.SwitchMediator;
import com.sevtinge.hyperceiler.settings.SettingsFragment;
import com.sevtinge.hyperceiler.settings.SettingsPageFragment;
import com.sevtinge.hyperceiler.utils.PersistConfig;
import com.sevtinge.hyperceiler.utils.XposedActivateHelper;


import com.sevtinge.hyperceiler.common.ui.HtActivity;
import com.sevtinge.hyperceiler.common.ui.HtEmbedding;
import fan.provider.Settings;
import fan.provision.OobeUtils;
import androidx.viewpager.widget.ViewPager;

public class HomePageActivity extends HtActivity
    implements ActivityCallback, IResult,
    PreferenceFragmentCompat.OnPreferenceStartFragmentCallback {

    private static final String STATE_CURRENT_PAGE = "home_current_page";

    public ViewPager mViewPager;
    public HomeContentAdapter mContentAdapter;

    public SwitchManager mSwitchManager;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(com.sevtinge.hyperceiler.utils.LanguageHelper.wrapContext(newBase));
    }

    /** HYPERTWEAKS: every tab page brings its own app bar; the activity adds none (it would stack a second title above it). */
    @Override
    protected boolean useScaffold() {
        return false;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (PersistConfig.isAprilFoolsThemeView) setTheme(R.style.HomePageAprilFoolsTheme);
        if (!OobeUtils.isProvisioned(this) && !OobeUtils.isDebugOobeMode(this)) {
            startActivity(new Intent(this, SplashActivity.class));
            finish();
            return;
        }
        // HYPERTWEAKS: an OS outside the verified range no longer closes the app. The home
        // banner says the tweaks are unverified instead (OsSupport).
        // Log health/import belongs to an explicit UI session, not Provider startup.
        LogManager.init(this, null, () -> XposedLogLoader.syncLogsToDatabaseSync(this));
        // Activity 启动阶段，绑定 UI 任务（如签名校验弹窗、公告展示）
        AppInitializer.initOnActivityCreate(this, this);
        // HYPERTWEAKS: the app opens on a section page in the two-pane view on wide screens, on the section list
        // pane (single pane, Settings' own list is the navigation) when it is a pane of Xiaomi Settings, and on this
        // tabbed list on narrow screens and for search. The check runs on every creation, so a split that opens or
        // closes (the activity is recreated) switches the view.
        boolean embedded = HtEmbedding.isEmbedded(this);
        if ((embedded || getResources().getConfiguration().screenWidthDp >= 840)
            && !getIntent().getBooleanExtra(SectionPane.EXTRA_SEARCH, false)
            && !getIntent().hasExtra(SectionPane.EXTRA_PAGE)) {
            String section = SectionPane.startSection(this);
            if (section != null) {
                Bundle args = new Bundle();
                args.putString(SectionPane.ARG_SECTION, section);
                new SubSettingLauncher(this)
                    .setDestination(embedded ? SectionPane.LIST_FRAGMENT : SectionPane.SECTION_FRAGMENT)
                    .setTitleText(embedded ? getString(com.sevtinge.hyperceiler.core.R.string.app_name) : SectionPane.titleOf(this, section))
                    .setArguments(embedded ? new Bundle() : args)
                    .setIsSecondLayerPage(true)
                    .launch();
                overridePendingTransition(0, 0);
                finish();
                return;
            }
        }
        setContentView(R.layout.activity_home);
        setupNavigation();
        // A pane of Settings: the page (search, App settings or About) stands alone, Settings' list is the navigation.
        if (embedded) mSwitchManager.hide();
        restoreCurrentPage(savedInstanceState);
        if (savedInstanceState == null && getIntent().hasExtra(SectionPane.EXTRA_PAGE)) {
            int page = getIntent().getIntExtra(SectionPane.EXTRA_PAGE, 0);
            mViewPager.setCurrentItem(page, false);
            mSwitchManager.setSelectedPosition(page, false);
        }
        // HYPERTWEAKS: no remote notice provider (no network call at all).
    }

    private void setupNavigation() {
        mSwitchManager = new SwitchManager(findViewById(R.id.container));

        boolean isFloating = AppSettingsStore.isFloatNavEnabled(this);

        NavigationStyle initialStyle = isFloating ? NavigationStyle.CAPSULE_ICON : NavigationStyle.BOTTOM_LABEL;
        mSwitchManager.addSwitchView(R.menu.bottom_nav_menu, initialStyle);

        // 后续变化通过 LiveData 监听
        LiveData<Boolean> isFloatNavEnabled = Settings.Global.getBooleanLiveData(
            this,
            AppSettingsStore.KEY_FLOAT_NAV,
            false
        );
        isFloatNavEnabled.observe(this, isEnabled -> {
            // Hook/备份链路仍依赖 prefs，保持镜像同步。
            PrefsBridge.putByApp(AppSettingsStore.PREF_FLOAT_NAV, isEnabled);
            mSwitchManager.setFloatingStyle(isEnabled);
        });

        mViewPager = findViewById(R.id.vp_fragments);
        rebuildContentPages();
        new SwitchMediator(mSwitchManager, mViewPager, true).attach();
    }

    private void rebuildContentPages() {
        mContentAdapter = new HomeContentAdapter(this);
        mContentAdapter.addFragment(new HomePageFragment());
        mContentAdapter.addFragment(new SettingsPageFragment());
        mContentAdapter.addFragment(new AboutPageFragment());

        mViewPager.setAdapter(mContentAdapter);
        mViewPager.setOffscreenPageLimit(3);
    }

    public void reloadPagesForLanguageChange() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        // 首页应用名和页面上下文都依赖当前 locale，直接重建能避免旧 Context 残留。
        IconTitleLoader.clearLabelCache();
        recreate();
    }

    private void restoreCurrentPage(@Nullable Bundle savedInstanceState) {
        if (savedInstanceState == null || mViewPager == null) {
            return;
        }
        int currentItem = savedInstanceState.getInt(STATE_CURRENT_PAGE, 0);
        mViewPager.setCurrentItem(currentItem, false);
        if (mSwitchManager != null) {
            mSwitchManager.setSelectedPosition(currentItem, false);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
    }

    public SwitchManager getSwitchManager() {
        return mSwitchManager;
    }

    @Override
    public boolean onPreferenceStartFragment(@NonNull PreferenceFragmentCompat caller, @NonNull Preference pref) {
        if (caller instanceof SettingsFragment || caller instanceof AboutSettingsFragment) {
            onStartSubSettingsForArguments(this, pref, false);
            return true;
        }
        return false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        PageDecorator.onResume();
        if (mContentAdapter != null) XposedActivateHelper.init(this);
    }

    @Override
    protected void onPause() {
        XposedActivateHelper.clear(this);
        super.onPause();
        PageDecorator.onPause();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        if (mViewPager != null) {
            outState.putInt(STATE_CURRENT_PAGE, mViewPager.getCurrentItem());
        }
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onDestroy() {
        XposedActivateHelper.clear(this);
        super.onDestroy();
    }
}
