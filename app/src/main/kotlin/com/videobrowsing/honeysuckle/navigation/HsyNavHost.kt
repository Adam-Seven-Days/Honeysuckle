package com.videobrowsing.honeysuckle.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.videobrowsing.honeysuckle.PlaybackMiniBar
import com.videobrowsing.honeysuckle.TabVisibility
import com.videobrowsing.honeysuckle.core.designsystem.icon.HsyIcons
import com.videobrowsing.honeysuckle.core.designsystem.ui.Icon
import com.videobrowsing.honeysuckle.core.designsystem.ui.NavigationBar
import com.videobrowsing.honeysuckle.core.designsystem.ui.NavigationBarItem
import com.videobrowsing.honeysuckle.core.designsystem.ui.NavigationRail
import com.videobrowsing.honeysuckle.core.designsystem.ui.NavigationRailItem
import com.videobrowsing.honeysuckle.core.designsystem.ui.Text
import com.videobrowsing.honeysuckle.core.player.PlaybackEngine
import com.videobrowsing.honeysuckle.feature.anime.ANIME_SEASON_ID_ARG
import com.videobrowsing.honeysuckle.feature.anime.AnimeDetailScreen
import com.videobrowsing.honeysuckle.feature.anime.AnimeScreen
import com.videobrowsing.honeysuckle.feature.diagnostics.PlaybackDiagnosticsScreen
import com.videobrowsing.honeysuckle.feature.dynamic.ARTICLE_ID_ARG
import com.videobrowsing.honeysuckle.feature.dynamic.ArticleScreen
import com.videobrowsing.honeysuckle.feature.dynamic.DynamicScreen
import com.videobrowsing.honeysuckle.feature.favorite.FavoriteScreen
import com.videobrowsing.honeysuckle.feature.favorite.WatchLaterScreen
import com.videobrowsing.honeysuckle.feature.history.HistoryScreen
import com.videobrowsing.honeysuckle.feature.home.HomeScreen
import com.videobrowsing.honeysuckle.feature.live.LIVE_ROOM_ID_ARG
import com.videobrowsing.honeysuckle.feature.live.LiveRoomScreen
import com.videobrowsing.honeysuckle.feature.live.LiveScreen
import com.videobrowsing.honeysuckle.feature.login.LoginScreen
import com.videobrowsing.honeysuckle.feature.message.MessageScreen
import com.videobrowsing.honeysuckle.feature.search.SearchScreen
import com.videobrowsing.honeysuckle.feature.settings.AboutScreen
import com.videobrowsing.honeysuckle.feature.settings.CacheScreen
import com.videobrowsing.honeysuckle.feature.settings.SETTINGS_SECTION_ARG
import com.videobrowsing.honeysuckle.feature.settings.SettingsScreen
import com.videobrowsing.honeysuckle.feature.settings.SettingsSection
import com.videobrowsing.honeysuckle.feature.settings.SettingsSectionScreen
import com.videobrowsing.honeysuckle.feature.space.SPACE_MID_ARG
import com.videobrowsing.honeysuckle.feature.space.SpaceScreen
import com.videobrowsing.honeysuckle.feature.user.MineScreen
import com.videobrowsing.honeysuckle.feature.user.MineViewModel
import com.videobrowsing.honeysuckle.feature.videodetail.CommentThreadScreen
import com.videobrowsing.honeysuckle.feature.videodetail.THREAD_AID_ARG
import com.videobrowsing.honeysuckle.feature.videodetail.THREAD_ROOT_ARG
import com.videobrowsing.honeysuckle.feature.videodetail.THREAD_UP_MID_ARG
import com.videobrowsing.honeysuckle.feature.videodetail.VIDEO_BVID_ARG
import com.videobrowsing.honeysuckle.feature.videodetail.VIDEO_CID_ARG
import com.videobrowsing.honeysuckle.feature.videodetail.VideoDetailCallbacks
import com.videobrowsing.honeysuckle.feature.videodetail.VideoDetailScreen

/**
 * 全局导航图。
 *
 * 三条口径写在这里,免得后来人以为是随手定的:
 *  - **startDestination 是首页**:那条"打开就看见内容";
 *  - **底部栏的格子跟着设置走**:默认五格(首页 / 动态 / 直播 / 番剧 / 我的),设置里可关掉中间三格;
 *    搜索走首页右上角,不占一个常年空着的格子;详情 / 搜索 / 登录都是压在栈上的二三级页,底栏在这些页上自动收起;
 *  - **所有能点开的入口都指向真目的地**:首页卡片、搜索结果、历史、我的页的"接着看"
 *    都走 [HsyRoute.video];返回用 `popBackStack`,不把详情页叠成两层。
 */
@Composable
fun HsyNavHost(
    engine: PlaybackEngine,
    navController: NavHostController = rememberNavController(),
    inPip: Boolean = false,
    tabVisibility: TabVisibility = TabVisibility(),
    /** 设置里的画中画总开关:关掉时应用内小窗与详情页的手动入口一起收掉 */
    pipEnabled: Boolean = true,
    /** 设置里的后台播放:与小窗一起关掉时,退出详情页就把声音暂停在退页那一刻 */
    backgroundPlayEnabled: Boolean = false,
    onVideoRouteChanged: (Boolean) -> Unit = {},
    onEnterPip: () -> Unit = {},
) {
    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route
    val onVideoRoute = currentRoute?.startsWith(VIDEO_ROUTE_PREFIX) == true
    // 楼中楼页是这一支视频评论区的上一层:小窗压在它脚下会把输入框整个盖住,而这里回播放就是按返回
    val miniBarHidden = onVideoRoute || currentRoute?.startsWith(THREAD_ROUTE_PREFIX) == true

    // 「退出视频」以返回栈为准而不是当前目的地:楼中楼、UP 空间是压在详情页上,栈里还有详情页就不算退出;
    // 最后一张详情页被拿走(按返回、宽屏切 tab)才是。画中画与后台播放都关着时,退页后没有任何一处
    // 接得住画面与声音 —— 小窗不出现,声音不该在看不见的地方继续;与 MainActivity.onStop 同一口径只暂停不释放,
    // 通知栏/锁屏按播放、重进详情页续播,接的都还是同一只播放器、同一个进度。
    val backStack by navController.currentBackStack.collectAsStateWithLifecycle()
    val videoInBackStack = backStack.any { it.destination.route?.startsWith(VIDEO_ROUTE_PREFIX) == true }
    val pauseHiddenVideo = shouldPauseHiddenVideo(videoInBackStack, inPip, pipEnabled, backgroundPlayEnabled)
    LaunchedEffect(videoInBackStack, inPip, pipEnabled, backgroundPlayEnabled) {
        if (pauseHiddenVideo) {
            // 不做 isPlaying 过滤:缓冲中的播放器读数不在播,playWhenReady 却已抬起,照样要拦
            engine.activeHost?.pause()
        }
    }
    // 设置里三个开关管的就是中间这三条;首页与我的永远在场
    val tabs = visibleTabs(tabVisibility)
    val showTabs = !inPip && tabs.any { it.first == currentRoute }

    // 格子被关掉时正停在那一屏(多窗口里改设置才会撞上):退回首页,别把用户留在一屏没有出口的地方
    val stuckOnHiddenTab = stuckOnHiddenTab(currentRoute, tabs)
    LaunchedEffect(stuckOnHiddenTab) {
        if (stuckOnHiddenTab) navController.switchTab(HsyRoute.HOME)
    }

    // 全屏是**窗口形态**,不是详情页的私事:读数放在壳这一层,侧栏才收得起来,
    // 而目的地子树因为别的原因重建时也不会把"正在全屏"抹掉。离开详情页就归位,免得把侧栏丢在别人脚下。
    var stageFullscreen by rememberSaveable { mutableStateOf(false) }

    // 壳层不替系统做决定,只把"现在是不是详情页"这一格交出去:按 Home 时进不进画中画由 Activity 判
    LaunchedEffect(onVideoRoute) {
        onVideoRouteChanged(onVideoRoute)
        if (!onVideoRoute) stageFullscreen = false
    }

    val openVideo: (String) -> Unit = { bvid -> navController.navigate(HsyRoute.video(bvid)) }
    val openSpace: (Long) -> Unit = { mid ->
        if (mid > 0L) navController.navigate(HsyRoute.space(mid))
    }
    // 两种壳层共用同一束回调:画中画关着时手动入口直接为 null,详情页据此收起按钮
    val shell = ShellCallbacks(
        inPip = inPip,
        onEnterPip = onEnterPip.takeIf { pipEnabled },
        pipEnabled = pipEnabled,
        stageFullscreen = stageFullscreen,
        onStageFullscreen = { stageFullscreen = it },
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // 600dp 是 Material 的 medium 断点,量的却是**这个窗口最短的那一边**而不是横着的那一边:
        // 手机转成横屏是 w914dp/h411dp,min 不动 —— 一次旋转不该把布局换成"内容 + 侧栏",
        // 也不该因此把整棵导航子树推倒重建(见下面 HsyGraph 只留一个调用点的理由)。
        val wide = minOf(maxWidth, maxHeight) >= WIDE_BREAKPOINT
        // 侧栏与底栏是壳,内容只有一个槽位:两边都调 HsyGraph 会让跨断点变成"拆了重建",
        // 全屏标志、pager、滚动位置这些跟着 remember 走的状态会一起没了(旋转时播放器重新落座就是这一条)。
        Row(modifier = Modifier.fillMaxSize()) {
            if (wide && !inPip && !stageFullscreen) {
                HsyNavRail(tabs, currentRoute) { navController.switchTab(it) }
            }
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    HsyGraph(navController, engine, miniBarHidden, NavActions(openVideo, openSpace), shell)
                }
                if (!wide && showTabs) HsyTabBar(tabs, currentRoute) { navController.switchTab(it) }
            }
        }
    }
}

/** 壳层替导航图转交的窗口状态与回调:收成一束,免得 HsyGraph 的参数越加越长 */
private class ShellCallbacks(
    val inPip: Boolean,
    /** null = 画中画已关,详情页不摆手动入口 */
    val onEnterPip: (() -> Unit)?,
    val pipEnabled: Boolean,
    /** 播放舞台正占满整窗:宽屏的侧栏在这时候也该收起来 */
    val stageFullscreen: Boolean,
    val onStageFullscreen: (Boolean) -> Unit,
)

/** 导航图里反复要用的一对"打开"入口:收成一束,免得每加一个入口就给 HsyGraph 添一参 */
private class NavActions(val openVideo: (String) -> Unit, val openSpace: (Long) -> Unit)

/** 设置里三个开关管的就是中间这三条;首页与我的永远在场 */
private fun visibleTabs(visibility: TabVisibility): List<Pair<String, Tab>> = TOP_LEVEL_TABS.filter { (route, _) ->
    when (route) {
        HsyRoute.DYNAMIC -> visibility.dynamic
        HsyRoute.LIVE -> visibility.live
        HsyRoute.ANIME -> visibility.anime
        else -> true
    }
}

/**
 * 导航图 + 小窗。
 *
 * 窄屏放在带底栏的 Scaffold 里、宽屏放在侧栏右边:两处的边距由各自的壳层给,
 * 这一层只管"内容画哪一屏",所以两种窗口形态共用同一份目的地表。
 *
 * [miniBarHidden] 由壳层算好:小窗是浮在内容上的,凡是脚下要有输入框或播放器的页面都得给它让位。
 */
@Composable
private fun HsyGraph(
    navController: NavHostController,
    engine: PlaybackEngine,
    miniBarHidden: Boolean,
    nav: NavActions,
    shell: ShellCallbacks,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        val context = LocalContext.current
        NavHost(
            navController = navController,
            startDestination = HsyRoute.HOME,
            modifier = Modifier.fillMaxSize(),
            enterTransition = hsyEnterTransition(TOP_LEVEL_ROUTES, context),
            exitTransition = hsyExitTransition(TOP_LEVEL_ROUTES, context),
            popEnterTransition = hsyPopEnterTransition(TOP_LEVEL_ROUTES, context),
            popExitTransition = hsyPopExitTransition(TOP_LEVEL_ROUTES, context),
            predictivePopEnterTransition = hsyPredictivePopEnterTransition(TOP_LEVEL_ROUTES, context),
            predictivePopExitTransition = hsyPredictivePopExitTransition(TOP_LEVEL_ROUTES, context),
        ) {
            tabDestinations(navController, nav.openVideo, nav.openSpace)
            pushedDestinations(navController, nav, shell)
        }
        if (shell.pipEnabled && !shell.inPip && !miniBarHidden) {
            PlaybackMiniBar(
                engine = engine,
                onOpen = nav.openVideo,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

private const val VIDEO_ROUTE_PREFIX = "video/"

/** 楼中楼页:同一支视频的评论区再往上一层,脚下要留输入框,小窗同样得让位 */
private const val THREAD_ROUTE_PREFIX = "comment-thread/"

/** 底栏五个顶层的家:首页 / 动态 / 直播 / 番剧 / 我的 */
private fun NavGraphBuilder.tabDestinations(
    navController: NavHostController,
    openVideo: (String) -> Unit,
    openSpace: (Long) -> Unit,
) {
    composable(HsyRoute.HOME) {
        HomeScreen(
            viewModel = hiltViewModel(),
            onOpenVideo = openVideo,
            onOpenSearch = { navController.navigate(HsyRoute.SEARCH) },
            onOpenMessages = { navController.navigate(HsyRoute.MESSAGES) },
            onOpenLogin = { navController.navigate(HsyRoute.LOGIN) },
        )
    }
    composable(HsyRoute.DYNAMIC) {
        DynamicScreen(
            viewModel = hiltViewModel(),
            onOpenVideo = openVideo,
            onOpenSpace = openSpace,
            onOpenArticle = { articleId -> navController.navigate(HsyRoute.article(articleId)) },
            onOpenLogin = { navController.navigate(HsyRoute.LOGIN) },
        )
    }
    composable(HsyRoute.LIVE) {
        LiveScreen(
            viewModel = hiltViewModel(),
            onOpenRoom = { roomId -> navController.navigate(HsyRoute.liveRoom(roomId)) },
        )
    }
    composable(HsyRoute.ANIME) {
        AnimeScreen(
            viewModel = hiltViewModel(),
            onOpenSeason = { seasonId -> navController.navigate(HsyRoute.animeSeason(seasonId)) },
        )
    }
    composable(HsyRoute.MINE) {
        val mineViewModel: MineViewModel = hiltViewModel()
        MineScreen(
            viewModel = mineViewModel,
            onNavigate = { target -> navController.navigate(HsyRoute.mine(target)) },
            onSignOut = mineViewModel::signOut,
        )
    }
}

/** 压在栈上的二三级页:返回一律回上一页,不进底栏 */
private fun NavGraphBuilder.pushedDestinations(
    navController: NavHostController,
    nav: NavActions,
    shell: ShellCallbacks,
) {
    val openVideo = nav.openVideo
    val openSpace = nav.openSpace
    managementDestinations(navController, openVideo)
    composable(HsyRoute.SEARCH) {
        SearchScreen(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
            onOpenVideo = openVideo,
            onOpenSpace = openSpace,
        )
    }
    composable(HsyRoute.LOGIN) {
        LoginScreen(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
            onDone = { navController.popBackStack() },
        )
    }
    composable(
        route = HsyRoute.VIDEO_PATTERN,
        arguments = listOf(
            navArgument(VIDEO_BVID_ARG) { type = NavType.StringType },
            navArgument(VIDEO_CID_ARG) {
                type = NavType.LongType
                defaultValue = 0L
            },
        ),
    ) {
        VideoDetailScreen(
            viewModel = hiltViewModel(),
            commentsViewModel = hiltViewModel(),
            callbacks = VideoDetailCallbacks(
                onBack = { navController.popBackStack() },
                onOpenVideo = openVideo,
                onOpenSeasonEpisode = { bvid, cid -> navController.navigate(HsyRoute.video(bvid, cid)) },
                onOpenSpace = openSpace,
                onOpenLogin = { navController.navigate(HsyRoute.LOGIN) },
                onOpenThread = { aid, rootId, upMid ->
                    navController.navigate(HsyRoute.commentThread(aid, rootId, upMid))
                },
                onEnterPip = shell.onEnterPip,
            ),
            inPip = shell.inPip,
            fullscreen = shell.stageFullscreen,
            onFullscreenChange = shell.onStageFullscreen,
        )
    }
    commentThreadDestination(navController, openSpace)
    extendedDestinations(navController, openVideo)
}

/**
 * 某一楼的楼中楼页:压在详情页之上,返回回评论区原来那一屏。
 *
 * 三个参数都进路由而不是从上一页的内存里取 —— 进程被系统回收后重建这一屏时,
 * 只有路由上的数还认得"哪一楼"。
 */
private fun NavGraphBuilder.commentThreadDestination(navController: NavHostController, openSpace: (Long) -> Unit) {
    composable(
        route = HsyRoute.COMMENT_THREAD_PATTERN,
        arguments = listOf(
            navArgument(THREAD_AID_ARG) { type = NavType.LongType },
            navArgument(THREAD_ROOT_ARG) { type = NavType.LongType },
            navArgument(THREAD_UP_MID_ARG) { type = NavType.LongType },
        ),
    ) {
        CommentThreadScreen(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
            onOpenLogin = { navController.navigate(HsyRoute.LOGIN) },
            onOpenSpace = openSpace,
        )
    }
}

/** 扩展屏的二级页:直播间 / 番剧详情 / UP 主空间(从各处深入,返回回上一页) */
private fun NavGraphBuilder.extendedDestinations(navController: NavHostController, openVideo: (String) -> Unit) {
    composable(
        route = HsyRoute.LIVE_ROOM_PATTERN,
        arguments = listOf(navArgument(LIVE_ROOM_ID_ARG) { type = NavType.LongType }),
    ) {
        LiveRoomScreen(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
        )
    }
    composable(
        route = HsyRoute.ANIME_PATTERN,
        arguments = listOf(navArgument(ANIME_SEASON_ID_ARG) { type = NavType.LongType }),
    ) {
        AnimeDetailScreen(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
            onOpenVideo = openVideo,
            onOpenSeason = { seasonId -> navController.navigate(HsyRoute.animeSeason(seasonId)) },
            onOpenLogin = { navController.navigate(HsyRoute.LOGIN) },
        )
    }
    composable(
        route = HsyRoute.SPACE_PATTERN,
        arguments = listOf(navArgument(SPACE_MID_ARG) { type = NavType.LongType }),
    ) {
        SpaceScreen(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
            onOpenVideo = openVideo,
            onOpenLogin = { navController.navigate(HsyRoute.LOGIN) },
        )
    }
    composable(
        route = HsyRoute.ARTICLE_PATTERN,
        arguments = listOf(navArgument(ARTICLE_ID_ARG) { type = NavType.LongType }),
    ) {
        ArticleScreen(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
        )
    }
}

/** 管理类二三级页(历史 / 收藏与稍后再看 / 设置 / 缓存 / 关于):它们只从「我的」或设置页深入,与播放链无关 */
private fun NavGraphBuilder.managementDestinations(navController: NavHostController, openVideo: (String) -> Unit) {
    composable(HsyRoute.HISTORY) {
        HistoryScreen(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
            onOpenVideo = openVideo,
        )
    }
    collectionDestinations(navController, openVideo)
    composable(HsyRoute.SETTINGS) {
        SettingsScreen(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
            onOpenSection = { section -> navController.navigate(HsyRoute.settingsSection(section.route)) },
            onOpenCache = { navController.navigate(HsyRoute.CACHE) },
        )
    }
    composable(
        route = HsyRoute.SETTINGS_SECTION_PATTERN,
        arguments = listOf(navArgument(SETTINGS_SECTION_ARG) { type = NavType.StringType }),
    ) { entry ->
        SettingsSectionScreen(
            viewModel = hiltViewModel(),
            section = SettingsSection.fromRoute(entry.arguments?.getString(SETTINGS_SECTION_ARG)),
            onBack = { navController.popBackStack() },
        )
    }
    composable(HsyRoute.CACHE) {
        CacheScreen(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
        )
    }
    composable(HsyRoute.DIAGNOSTICS) {
        PlaybackDiagnosticsScreen(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
        )
    }
    composable(HsyRoute.ABOUT) {
        AboutScreen(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
        )
    }
    composable(HsyRoute.MESSAGES) {
        MessageScreen(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
            onOpenVideo = openVideo,
            onOpenLogin = { navController.navigate(HsyRoute.LOGIN) },
        )
    }
}

/**
 * 账号名下那两份清单:收藏夹与稍后再看。
 *
 * 两页都在 `:feature:favorite` 里,都是账号在平台上的清单(本机不留副本),都要给游客留一条进扫码页的路,
 * 所以摆在一起注册 —— 第三份清单要加的时候,照这一处抄就够。
 */
private fun NavGraphBuilder.collectionDestinations(navController: NavHostController, openVideo: (String) -> Unit) {
    composable(HsyRoute.WATCH_LATER) {
        WatchLaterScreen(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
            onOpenVideo = openVideo,
            onOpenLogin = { navController.navigate(HsyRoute.LOGIN) },
        )
    }
    composable(HsyRoute.FAVORITES) {
        FavoriteScreen(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
            onOpenVideo = openVideo,
            onOpenLogin = { navController.navigate(HsyRoute.LOGIN) },
        )
    }
}

/** Material 的 medium 断点:再窄就不够"内容 + 一条侧栏"并排 */
private val WIDE_BREAKPOINT = 600.dp

/**
 * 顶层 tab 之间来回切,而不是把新的一份堆上返回栈。
 *
 * `saveState`/`restoreState` 让"首页刷到第 30 条 → 去我的 → 回来"不必重取一遍也不用滚回顶部;
 * `launchSingleTop` 防连点把同一个目的地叠成两层。这套语义在 [popUpTo] 起点上,不是随手写的样板。
 */
private fun NavHostController.switchTab(route: String) {
    if (currentDestination?.route == route) return
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
