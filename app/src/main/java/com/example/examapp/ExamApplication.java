package com.example.examapp;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.examapp.utils.ThemeManager;

/**
 * Application entry point that applies saved night mode and Paper Scholar system bar colors.
 */
public class ExamApplication extends Application {

    /** 应用启动时加载已保存的主题，并为新建页面注册系统栏样式回调。 */
    @Override
    public void onCreate() {
        super.onCreate();
        ThemeManager.applySavedTheme(this);

        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            /** 页面创建后应用主题对应的状态栏和导航栏配色。 */
            @Override
            public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
                ThemeManager.applySystemBars(activity);
            }

            /** 满足生命周期回调接口，页面启动阶段无需同步系统栏。 */
            @Override
            public void onActivityStarted(@NonNull Activity activity) {
            }

            /** 满足生命周期回调接口，页面恢复阶段无需同步系统栏。 */
            @Override
            public void onActivityResumed(@NonNull Activity activity) {
            }

            /** 满足生命周期回调接口，页面暂停阶段无需保存主题状态。 */
            @Override
            public void onActivityPaused(@NonNull Activity activity) {
            }

            /** 满足生命周期回调接口，页面停止阶段无需释放主题资源。 */
            @Override
            public void onActivityStopped(@NonNull Activity activity) {
            }

            /** 满足生命周期回调接口，系统栏样式由主题配置恢复。 */
            @Override
            public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {
            }

            /** 满足生命周期回调接口，页面销毁阶段无需处理主题配置。 */
            @Override
            public void onActivityDestroyed(@NonNull Activity activity) {
            }
        });
    }
}
