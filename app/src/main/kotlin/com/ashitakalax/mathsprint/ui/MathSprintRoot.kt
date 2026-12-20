package com.ashitakalax.mathsprint.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.GameMode
import com.ashitakalax.mathsprint.domain.model.GradePlan
import com.ashitakalax.mathsprint.domain.model.PlayLevels
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.puzzle.PuzzleType
import com.ashitakalax.mathsprint.ui.duel.DuelScreen
import com.ashitakalax.mathsprint.ui.duel.DuelSetupScreen
import com.ashitakalax.mathsprint.ui.game.GameScreen
import com.ashitakalax.mathsprint.ui.home.HomeAction
import com.ashitakalax.mathsprint.ui.home.HomeScreen
import com.ashitakalax.mathsprint.ui.learn.LearnScreen
import com.ashitakalax.mathsprint.ui.navigation.BadgesRoute
import com.ashitakalax.mathsprint.ui.navigation.DuelRoute
import com.ashitakalax.mathsprint.ui.navigation.DuelSetupRoute
import com.ashitakalax.mathsprint.ui.navigation.GameRoute
import com.ashitakalax.mathsprint.ui.navigation.HomeRoute
import com.ashitakalax.mathsprint.ui.navigation.LearnRoute
import com.ashitakalax.mathsprint.ui.navigation.LevelMapRoute
import com.ashitakalax.mathsprint.ui.navigation.OnlineRoute
import com.ashitakalax.mathsprint.ui.navigation.ProfileEditRoute
import com.ashitakalax.mathsprint.ui.navigation.ProfilesRoute
import com.ashitakalax.mathsprint.ui.navigation.ProgressRoute
import com.ashitakalax.mathsprint.ui.navigation.PuzzleLevelsRoute
import com.ashitakalax.mathsprint.ui.navigation.PuzzleRoute
import com.ashitakalax.mathsprint.ui.navigation.PuzzlesRoute
import com.ashitakalax.mathsprint.ui.navigation.Route
import com.ashitakalax.mathsprint.ui.navigation.SettingsRoute
import com.ashitakalax.mathsprint.ui.navigation.SetupRoute
import com.ashitakalax.mathsprint.ui.navigation.ShopRoute
import com.ashitakalax.mathsprint.ui.navigation.SolverRoute
import com.ashitakalax.mathsprint.ui.navigation.TablesRoute
import com.ashitakalax.mathsprint.ui.navigation.TestBuilderRoute
import com.ashitakalax.mathsprint.ui.navigation.TopicsRoute
import com.ashitakalax.mathsprint.ui.online.OnlineScreen
import com.ashitakalax.mathsprint.ui.profile.ProfileEditScreen
import com.ashitakalax.mathsprint.ui.profile.ProfilesScreen
import com.ashitakalax.mathsprint.ui.progress.BadgesScreen
import com.ashitakalax.mathsprint.ui.progress.ProgressScreen
import com.ashitakalax.mathsprint.ui.puzzles.PuzzleLevelsScreen
import com.ashitakalax.mathsprint.ui.puzzles.PuzzleScreen
import com.ashitakalax.mathsprint.ui.puzzles.PuzzlesScreen
import com.ashitakalax.mathsprint.ui.settings.SettingsScreen
import com.ashitakalax.mathsprint.ui.shop.ShopScreen
import com.ashitakalax.mathsprint.ui.solver.SolverScreen
import com.ashitakalax.mathsprint.ui.tables.TablesScreen
import com.ashitakalax.mathsprint.ui.test.TestBuilderScreen
import com.ashitakalax.mathsprint.ui.topics.LevelMapScreen
import com.ashitakalax.mathsprint.ui.topics.SetupScreen
import com.ashitakalax.mathsprint.ui.topics.TopicsScreen

/**
 * Where the app starts: a first player is made on the first run; with one player the picker
 * is skipped; with several, the picker asks who is playing.
 */
fun startRoute(state: AppUiState): Route = when {
    state.profiles.isEmpty() -> ProfileEditRoute()
    state.profiles.size == 1 -> HomeRoute
    else -> ProfilesRoute
}

/** The daily challenge for a player's grade: ten questions from the topics that grade works on. */
fun dailyRoute(grade: Int): GameRoute = GameRoute(
    mode = GameMode.DAILY.name,
    topics = GradePlan.topics(grade).joinToString(",") { it.name },
    difficulty = GradePlan.difficulty(grade).name,
)

/** A Play level as a game. */
fun levelRoute(topics: String, level: Int): GameRoute = GameRoute(
    mode = GameMode.PLAY.name,
    topics = topics,
    difficulty = Difficulty.forLevel(level).name,
    count = PlayLevels.questionCount(level),
    level = level,
)

/**
 * Every screen and how they link. Back buttons pop only while their screen is resumed, so a
 * second tap during the exit animation can't pop the screen underneath too.
 */
@Composable
fun MathSprintRoot(app: AppUiState, vm: AppViewModel, nav: NavHostController = rememberNavController()) {
    val start = remember { startRoute(app) }
    fun home() = nav.navigate(HomeRoute) { popUpTo(nav.graph.id) { inclusive = true } }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        NavHost(nav, startDestination = start) {
            composable<ProfilesRoute> {
                val back = dropUnlessResumed { nav.popBackStack() }
                ProfilesScreen(
                    profiles = app.profiles,
                    onSelect = { p ->
                        vm.selectProfile(p.id)
                        home()
                    },
                    onEdit = { p -> nav.navigate(ProfileEditRoute(p.id)) },
                    onAdd = { nav.navigate(ProfileEditRoute()) },
                    onBack = if (nav.previousBackStackEntry != null) back else null,
                )
            }
            composable<ProfileEditRoute> {
                val back = dropUnlessResumed { nav.popBackStack() }
                val canGoBack = nav.previousBackStackEntry != null
                ProfileEditScreen(
                    onDone = { if (canGoBack) back() else home() },
                    onBack = if (canGoBack) back else null,
                )
            }
            composable<HomeRoute> {
                val active = app.active
                if (active == null) {
                    // The player in use was removed, or none was picked yet.
                    LaunchedEffect(app.profiles) {
                        when (app.profiles.size) {
                            0 -> nav.navigate(ProfileEditRoute()) { popUpTo(nav.graph.id) { inclusive = true } }
                            1 -> vm.selectProfile(app.profiles.first().id)
                            else -> nav.navigate(ProfilesRoute) { popUpTo(nav.graph.id) { inclusive = true } }
                        }
                    }
                } else {
                    HomeScreen(active, onAction = { action ->
                        when (action) {
                            HomeAction.LEARN -> nav.navigate(TopicsRoute(GameMode.LEARN.name))
                            HomeAction.PLAY -> nav.navigate(TopicsRoute(GameMode.PLAY.name))
                            HomeAction.PRACTICE -> nav.navigate(TopicsRoute(GameMode.PRACTICE.name))
                            HomeAction.QUIZ -> nav.navigate(TopicsRoute(GameMode.QUIZ.name))
                            HomeAction.TEST -> nav.navigate(TestBuilderRoute)
                            HomeAction.DUEL -> nav.navigate(DuelSetupRoute)
                            HomeAction.PUZZLES -> nav.navigate(PuzzlesRoute)
                            HomeAction.TABLES -> nav.navigate(TablesRoute)
                            HomeAction.SOLVER -> nav.navigate(SolverRoute)
                            HomeAction.ONLINE -> nav.navigate(OnlineRoute)
                            HomeAction.DAILY -> nav.navigate(dailyRoute(active.gradeLevel))
                            HomeAction.PROGRESS -> nav.navigate(ProgressRoute)
                            HomeAction.BADGES -> nav.navigate(BadgesRoute)
                            HomeAction.SHOP -> nav.navigate(ShopRoute)
                            HomeAction.SETTINGS -> nav.navigate(SettingsRoute)
                            HomeAction.SWITCH_PLAYER -> nav.navigate(ProfilesRoute)
                        }
                    })
                }
            }
            composable<TopicsRoute> { entry ->
                val back = dropUnlessResumed { nav.popBackStack() }
                val mode = GameMode.valueOf(entry.toRoute<TopicsRoute>().mode)
                TopicsScreen(mode, onTopic = { topic ->
                    when (mode) {
                        GameMode.LEARN -> nav.navigate(LearnRoute(topic.name))
                        GameMode.PLAY -> nav.navigate(LevelMapRoute(topic.name))
                        else -> nav.navigate(SetupRoute(mode.name, topic.name))
                    }
                }, onBack = back)
            }
            composable<LearnRoute> {
                val back = dropUnlessResumed { nav.popBackStack() }
                LearnScreen(onPractice = { topic, difficulty ->
                    nav.navigate(GameRoute(GameMode.PRACTICE.name, topic.name, difficulty.name))
                }, onBack = back)
            }
            composable<LevelMapRoute> { entry ->
                val back = dropUnlessResumed { nav.popBackStack() }
                val topic = Topic.valueOf(entry.toRoute<LevelMapRoute>().topic)
                LevelMapScreen(topic, onLevel = { nav.navigate(it) }, onBack = back)
            }
            composable<SetupRoute> { entry ->
                val back = dropUnlessResumed { nav.popBackStack() }
                val route = entry.toRoute<SetupRoute>()
                SetupScreen(GameMode.valueOf(route.mode), Topic.valueOf(route.topic), onStart = { nav.navigate(it) }, onBack = back)
            }
            composable<GameRoute> { entry ->
                val back = dropUnlessResumed { nav.popBackStack() }
                val route = entry.toRoute<GameRoute>()
                GameScreen(
                    onExit = back,
                    onNextLevel = { level ->
                        nav.navigate(levelRoute(route.topics, level)) { popUpTo<GameRoute> { inclusive = true } }
                    },
                )
            }
            composable<TestBuilderRoute> {
                val back = dropUnlessResumed { nav.popBackStack() }
                TestBuilderScreen(onStart = { nav.navigate(it) }, onBack = back)
            }
            composable<TablesRoute> {
                val back = dropUnlessResumed { nav.popBackStack() }
                TablesScreen(onStudy = { topic, table, ordered ->
                    nav.navigate(GameRoute(GameMode.PRACTICE.name, topic.name, Difficulty.ELEMENTARY.name, focusTable = table, ordered = ordered))
                }, onBack = back)
            }
            composable<DuelSetupRoute> {
                val back = dropUnlessResumed { nav.popBackStack() }
                DuelSetupScreen(onStart = { nav.navigate(it) }, onBack = back)
            }
            composable<DuelRoute> {
                val back = dropUnlessResumed { nav.popBackStack() }
                DuelScreen(onExit = back)
            }
            composable<OnlineRoute> {
                val back = dropUnlessResumed { nav.popBackStack() }
                OnlineScreen(onBack = back)
            }
            composable<PuzzlesRoute> {
                val back = dropUnlessResumed { nav.popBackStack() }
                PuzzlesScreen(onType = { nav.navigate(PuzzleLevelsRoute(it.name)) }, onBack = back)
            }
            composable<PuzzleLevelsRoute> { entry ->
                val back = dropUnlessResumed { nav.popBackStack() }
                val type = PuzzleType.valueOf(entry.toRoute<PuzzleLevelsRoute>().type)
                PuzzleLevelsScreen(type, onLevel = { level -> nav.navigate(PuzzleRoute(type.name, level)) }, onBack = back)
            }
            composable<PuzzleRoute> {
                val back = dropUnlessResumed { nav.popBackStack() }
                PuzzleScreen(onLevel = { next -> nav.navigate(next) { popUpTo<PuzzleRoute> { inclusive = true } } }, onBack = back)
            }
            composable<SolverRoute> {
                val back = dropUnlessResumed { nav.popBackStack() }
                SolverScreen(onBack = back)
            }
            composable<ProgressRoute> {
                val back = dropUnlessResumed { nav.popBackStack() }
                ProgressScreen(onBack = back)
            }
            composable<BadgesRoute> {
                val back = dropUnlessResumed { nav.popBackStack() }
                BadgesScreen(onBack = back)
            }
            composable<ShopRoute> {
                val back = dropUnlessResumed { nav.popBackStack() }
                ShopScreen(onBack = back)
            }
            composable<SettingsRoute> {
                val back = dropUnlessResumed { nav.popBackStack() }
                SettingsScreen(
                    onEditPlayer = { id -> nav.navigate(ProfileEditRoute(id)) },
                    onAddPlayer = { nav.navigate(ProfileEditRoute()) },
                    onBack = back,
                )
            }
        }
    }
}
