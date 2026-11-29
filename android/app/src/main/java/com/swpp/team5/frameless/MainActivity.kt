package com.swpp.team5.frameless

import com.swpp.team5.frameless.ui.components.configureArticleImages
import android.os.Bundle
import android.content.Context
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.swpp.team5.frameless.data.AuthRepository
import com.swpp.team5.frameless.data.NewsRepository
import com.swpp.team5.frameless.data.SharedPrefsAppearanceStore
import com.swpp.team5.frameless.data.SharedPrefsTutorialStore
import com.swpp.team5.frameless.data.startupContext
import com.swpp.team5.frameless.telemetry.FirebaseTelemetry
import com.swpp.team5.frameless.telemetry.Telemetry
import com.swpp.team5.frameless.ui.FrameLESSApp
import com.swpp.team5.frameless.ui.viewmodel.AppearanceViewModel
import com.swpp.team5.frameless.ui.viewmodel.AuthViewModel
import com.swpp.team5.frameless.ui.viewmodel.NewsViewModel
import com.swpp.team5.frameless.ui.viewmodel.TutorialViewModel

/** 앱 시작만 담당한다. 화면과 상태는 ui 패키지에 있다. */
class MainActivity : ComponentActivity() {
    /** Firebase Analytics when the build has a google-services.json; otherwise events are dropped. */
    private val telemetry: Telemetry by lazy { FirebaseTelemetry.create(applicationContext) }
    private val newsViewModel: NewsViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                NewsViewModel(NewsRepository(applicationContext), telemetry) as T
        }
    }
    private val authViewModel: AuthViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AuthViewModel(AuthRepository(applicationContext)) as T
        }
    }
    private val tutorialViewModel: TutorialViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T =
                TutorialViewModel(SharedPrefsTutorialStore(applicationContext), telemetry) as T
        }
    }
    private val appearanceViewModel: AppearanceViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppearanceViewModel(SharedPrefsAppearanceStore(applicationContext)) as T
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(startupContext(newBase, SharedPrefsAppearanceStore(newBase).mode))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { authViewModel.isRestoring }
        splash.setOnExitAnimationListener { view ->
            // Fade the mark over an opaque launch surface so Home never ghosts
            // through the still-visible logo during the handoff.
            view.view.setBackgroundColor(getColor(R.color.startup_background))
            view.iconView.animate().alpha(0f).setDuration(140L).withEndAction { view.remove() }.start()
        }
        configureArticleImages()
        setContent { FrameLESSApp(newsViewModel, authViewModel, tutorialViewModel, appearanceViewModel) }
    }
}
